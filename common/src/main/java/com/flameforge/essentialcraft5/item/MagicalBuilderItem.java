package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IMRUHandlerItem;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.mru.MRUItemStorage;
import com.flameforge.essentialcraft5.registry.ECBuilder;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// 原作两端都执行（客户端也改方块，留下幽灵方块）、整个选区一刻做完、掉落撒一地；现在只在服务端分帧做，掉落进背包。
// 选定方块不记朝向（原作连 meta 一起记，楼梯、横放的原木常找不到材料），放的时候按视线和物品自己的规则算。
public class MagicalBuilderItem extends MRUStaffItem {

    private final BuilderMode mode;

    public MagicalBuilderItem(Properties properties, BuilderMode mode) {
        super(properties);
        this.mode = mode;
    }

    public BuilderMode mode() {
        return mode;
    }

    // 容量每次读写时按物品当时的档位算，不在创建时定死：升格后上限要立刻变大，已存的 MRU 照留
    @Override
    public IMRUHandlerItem createMRUHandler(ItemStack stack) {
        return new MRUItemStorage(stack, s -> BuilderTier.of(s).mruCapacity(), null);
    }

    @Override
    public Component getName(ItemStack stack) {
        if (BuilderTier.of(stack) == BuilderTier.ASCENDED) {
            return Component.translatable(getDescriptionId(stack) + ".ascended");
        }
        return super.getName(stack);
    }

    @Override
    public List<ItemStack> creativeVariants() {
        List<ItemStack> out = new ArrayList<>(super.creativeVariants());
        if (mode == BuilderMode.FILL && !(this instanceof PavingWandItem)) {
            ItemStack ascended = new ItemStack(this);
            StackData.edit(ascended, d -> d.putInt(BuilderTier.TAG_TIER, BuilderTier.ASCENDED.level()));
            ECCapabilities.mruItem(ascended).ifPresent(handler -> handler.setMRU(handler.getMaxMRU()));
            out.add(ascended);
        }
        return out;
    }

    // 走 onItemUseFirst 不走 useOn：要赶在方块自己的右键之前，点箱子、门时不打开它们。
    // 服务端做没做成都不返回 PASS，这一下到此为止。
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!ECProtection.isRealPlayer(player)) {
            return InteractionResult.PASS;
        }
        BlockPos pos = context.getClickedPos();
        if (player.isSecondaryUseActive()) {
            return recordBlock(player, stack, level, pos) ? InteractionResult.CONSUME : InteractionResult.FAIL;
        }
        if (BuilderSelection.shape(stack).sized()) {
            if (player instanceof ServerPlayer serverPlayer) {
                if (BuilderJobs.requestThrottled(serverPlayer)) {
                    return InteractionResult.CONSUME;
                }
                BuilderJobs.StartResult result = BuilderJobs.request(serverPlayer, context.getHand(),
                        new BuilderShapes.Hit(pos, context.getClickedFace()), true);
                return accepted(result) ? InteractionResult.CONSUME : InteractionResult.FAIL;
            }
            return InteractionResult.FAIL;
        }
        if (player instanceof ServerPlayer serverPlayer && BuilderSelection.second(stack) != null
                && BuilderSelection.inDimension(stack, level.dimension())) {
            if (BuilderJobs.awaitingConfirm(serverPlayer, stack)) {
                if (BuilderJobs.requestThrottled(serverPlayer)) {
                    return InteractionResult.CONSUME;
                }
                BuilderJobs.StartResult result = BuilderJobs.request(serverPlayer, context.getHand(), null, true);
                return accepted(result) ? InteractionResult.CONSUME : InteractionResult.FAIL;
            }
            if (BuilderJobs.isRunning(serverPlayer.getUUID())) {
                tell(player, Component.translatable("message.essentialcraft5.builder.busy"));
                return InteractionResult.CONSUME;
            }
        }
        return selectPoint(player, stack, level, pos) != PointResult.REJECTED ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }

    public enum PointResult {
        FIRST,
        SECOND,
        BOTH_SET,
        REJECTED
    }

    public static PointResult selectPoint(Player player, ItemStack stack, Level level, BlockPos pos) {
        BlockPos first = BuilderSelection.first(stack);
        if (first == null || !BuilderSelection.inDimension(stack, level.dimension())) {
            BuilderSelection.setFirst(stack, pos, level.dimension());
            tell(player, Component.translatable("message.essentialcraft5.builder.first", pos.getX(), pos.getY(), pos.getZ()));
            return PointResult.FIRST;
        }
        if (BuilderSelection.second(stack) != null) {
            tell(player, Component.translatable("message.essentialcraft5.builder.both_set"));
            return PointResult.BOTH_SET;
        }
        BuilderTier.Stats stats = BuilderTier.stats(stack);
        double distance = BuilderSelection.distance(first, pos);
        int maxDistance = stats.maxPointDistance();
        if (distance > maxDistance) {
            tellError(player, Component.translatable("message.essentialcraft5.builder.too_far", String.format(Locale.ROOT, "%.1f", distance), maxDistance));
            return PointResult.REJECTED;
        }
        long volume = BuilderSelection.volume(first, pos);
        int maxVolume = stats.maxVolume();
        if (volume > maxVolume) {
            tellError(player, Component.translatable("message.essentialcraft5.builder.too_big", volume, maxVolume));
            return PointResult.REJECTED;
        }
        BuilderSelection.setSecond(stack, pos);
        tell(player, Component.translatable("message.essentialcraft5.builder.second", pos.getX(), pos.getY(), pos.getZ()));
        return PointResult.SECOND;
    }

    public static boolean recordBlock(Player player, ItemStack stack, Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (recordFailure(state, level, pos) != null) {
            tellError(player, Component.translatable("message.essentialcraft5.builder.cannot_select", state.getBlock().getName()));
            return false;
        }
        BuilderSelection.setStoredBlock(stack, BuiltInRegistries.BLOCK.getKey(state.getBlock()));
        tell(player, Component.translatable("message.essentialcraft5.builder.block", state.getBlock().getName()));
        return true;
    }

    // 带方块实体的不能选：放置只改方块、不调 setPlacedBy，机器没有主人，别的模组靠 setPlacedBy 初始化的方块会坏。
    // 门、床、高花这类分两半的也一样，另一半要靠 setPlacedBy 补；细雪桶放下会吞掉物品本身。
    @Nullable
    public static String recordFailure(BlockState state, BlockGetter level, BlockPos pos) {
        if (state.isAir()) {
            return "air";
        }
        if (state.liquid()) {
            return "liquid";
        }
        Item item = state.getBlock().asItem();
        if (item == Items.AIR) {
            return "no_item";
        }
        if (state.getDestroySpeed(level, pos) < 0F) {
            return "unbreakable";
        }
        if (state.hasBlockEntity()) {
            return "block_entity";
        }
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || state.hasProperty(BlockStateProperties.BED_PART)) {
            return "two_part";
        }
        if (item instanceof SolidBucketItem) {
            return "bucket";
        }
        if (state.is(ECBuilder.BUILDER_BLACKLIST)) {
            return "blacklisted";
        }
        return null;
    }

    // 开工时再查一遍：标签改了、方块被换掉以后不再能选的当没选
    @Nullable
    public static Block storedBlock(ItemStack stack) {
        ResourceLocation id = BuilderSelection.storedBlock(stack);
        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) {
            return null;
        }
        Block block = BuiltInRegistries.BLOCK.get(id);
        if (block == null || block == Blocks.AIR) {
            return null;
        }
        return recordFailure(block.defaultBlockState(), EmptyBlockGetter.INSTANCE, BlockPos.ZERO) == null ? block : null;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }
        if (!(player instanceof ServerPlayer serverPlayer) || !ECProtection.isRealPlayer(player)) {
            return InteractionResultHolder.pass(stack);
        }
        if (player.isSecondaryUseActive()) {
            if (!BuilderJobs.stop(serverPlayer)) {
                if (BuilderSelection.shape(stack).sized()) {
                    tell(player, Component.translatable("message.essentialcraft5.builder.undo_hint"));
                } else {
                    BuilderSelection.clearPoints(stack);
                    tell(player, Component.translatable("message.essentialcraft5.builder.reset"));
                }
            }
            return InteractionResultHolder.consume(stack);
        }
        if (BuilderJobs.requestThrottled(serverPlayer)) {
            return InteractionResultHolder.consume(stack);
        }
        BuilderJobs.StartResult result = BuilderJobs.request(serverPlayer, hand, null, true);
        return accepted(result) ? InteractionResultHolder.consume(stack) : InteractionResultHolder.fail(stack);
    }

    private static boolean accepted(BuilderJobs.StartResult result) {
        return result == BuilderJobs.StartResult.STARTED || result == BuilderJobs.StartResult.QUEUED
                || result == BuilderJobs.StartResult.NEEDS_CONFIRM || result == BuilderJobs.StartResult.SURVEYING;
    }

    // 顺序同原作：模式、两个点、选定方块，再是 MRU
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Level level = context.level();
        BuilderTier.Stats stats = BuilderTier.stats(stack);
        if (mode == BuilderMode.REPLACE_ALL) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.builder.mode." + mode.id(), stats.placeCost(), stats.replaceCost())
                    .withStyle(ChatFormatting.DARK_PURPLE));
        } else {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.builder.mode." + mode.id(), stats.modeCost(mode)).withStyle(ChatFormatting.DARK_PURPLE));
        }
        tierTooltip(stats, tooltip);
        moduleTooltip(stack, stats, tooltip);
        BuilderShape shape = BuilderSelection.shape(stack);
        Component shapeName = Component.translatable("message.essentialcraft5.builder.shape." + shape.id());
        if (shape.resizable()) {
            int[] size = BuilderSelection.size(stack, shape);
            tooltip.add(Component.translatable("tooltip.essentialcraft5.builder.shape_sized", shapeName, size[0], size[1]).withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.builder.shape", shapeName).withStyle(ChatFormatting.GRAY));
        }
        BlockPos first = BuilderSelection.first(stack);
        BlockPos second = BuilderSelection.second(stack);
        if (first != null && !shape.sized()) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.builder.p1", first.getX(), first.getY(), first.getZ()).withStyle(ChatFormatting.GRAY));
        }
        if (second != null && !shape.sized()) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.builder.p2", second.getX(), second.getY(), second.getZ()).withStyle(ChatFormatting.GRAY));
        }
        ResourceLocation dimension = BuilderSelection.dimension(stack);
        if (first != null && dimension != null && level != null && !level.dimension().location().equals(dimension)) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.builder.other_dimension", dimension.toString()).withStyle(ChatFormatting.GRAY));
        }
        ResourceLocation stored = BuilderSelection.storedBlock(stack);
        if (stored != null && BuiltInRegistries.BLOCK.containsKey(stored)) {
            Block block = BuiltInRegistries.BLOCK.get(stored);
            if (block != null) {
                tooltip.add(Component.translatable("tooltip.essentialcraft5.builder.block", block.getName()).withStyle(ChatFormatting.GRAY));
            }
        }
        mruTooltip(stack, tooltip);
        if (shape == BuilderShape.FACE) {
            tooltip.add(usage("tooltip.essentialcraft5.builder.use_face"));
        } else if (shape.sized()) {
            tooltip.add(usage("tooltip.essentialcraft5.builder.use_plane"));
        } else {
            tooltip.add(usage("tooltip.essentialcraft5.builder.use_blocks"));
            tooltip.add(usage("tooltip.essentialcraft5.builder.use_air"));
        }
        // 魔杖键的名字由客户端按当前绑定显示（keybind 文本）
        tooltip.add(usage(shape.resizable() ? "tooltip.essentialcraft5.builder.wand_key_sized" : "tooltip.essentialcraft5.builder.wand_key",
                Component.keybind("key.essentialcraft5.builder_wand")));
        tooltip.add(usage(stats.tier() == BuilderTier.PAVER ? "tooltip.essentialcraft5.builder.paver_upgrade" : "tooltip.essentialcraft5.builder.cycle"));
    }

    static void tierTooltip(BuilderTier.Stats stats, List<Component> tooltip) {
        tooltip.add(Component.translatable("tooltip.essentialcraft5.builder.tier." + stats.tier().level(),
                stats.maxVolume(), stats.maxSide(), stats.maxReach()).withStyle(ChatFormatting.GRAY));
        if (stats.tier() == BuilderTier.PAVER) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.builder.tier.paver_limits").withStyle(ChatFormatting.GRAY));
        } else if (stats.undoDepth() > 1) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.builder.tier.undo_depth", stats.undoDepth()).withStyle(ChatFormatting.GRAY));
        }
    }

    public static void moduleTooltip(ItemStack stack, BuilderTier.Stats stats, List<Component> tooltip) {
        List<BuilderModules.Kind> modules = BuilderModules.active(stack);
        if (modules.isEmpty()) {
            return;
        }
        MutableComponent names = Component.empty();
        for (int i = 0; i < modules.size(); i++) {
            if (i > 0) {
                names.append(Component.translatable("tooltip.essentialcraft5.builder.modules.separator"));
            }
            names.append(Component.translatable("tooltip.essentialcraft5.builder.modules." + modules.get(i).id()));
        }
        tooltip.add(Component.translatable("tooltip.essentialcraft5.builder.modules", modules.size(), stats.moduleSlots(), names)
                .withStyle(ChatFormatting.GRAY));
    }

    static void tell(Player player, Component message) {
        player.displayClientMessage(message.copy().withStyle(ChatFormatting.DARK_PURPLE), true);
    }

    static void tellError(Player player, Component message) {
        player.displayClientMessage(message.copy().withStyle(ChatFormatting.RED), true);
    }
}
