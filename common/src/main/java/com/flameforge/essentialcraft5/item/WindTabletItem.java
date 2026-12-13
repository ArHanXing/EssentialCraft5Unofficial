package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.WindAffinity;
import com.flameforge.essentialcraft5.client.WindClient;
import com.flameforge.essentialcraft5.hoanna.portal.HoannaPortalPlacer;
import com.flameforge.essentialcraft5.hoanna.portal.HoannaPortalShape;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.mru.MRUItemStorage;
import com.flameforge.essentialcraft5.player.WindWishes;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECHoannaPortal;
import com.flameforge.essentialcraft5.registry.ECWind;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fml.DistExecutor;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 整片一次 captureGuarded、放行后才扣 MRU：不能靠 Forge 放置捕获的回滚退，MRUDrain 会先扣身上别的储存物品，被拒时只还原手上石板的 NBT。
// 1.20.1 只有主世界和下界能点燃下界门，海纳尔那侧的门被拆了只能拿石板补框修，所以开关关掉也不挡海纳尔里补门；原作先扣再判断、逐格换不发事件，都改了。
public class WindTabletItem extends Item implements CreativeVariants {

    /** 原作 ItemMRUGeneric.maxMRU 的默认值 */
    public static final int MAX_MRU = 5000;
    // 原作换门的花费
    public static final int PORTAL_COST = 500;
    /** 风之真名（原作写死，专有名词不翻译） */
    public static final String WIND_NAME = "Owethanna Else Hugaida";
    private static final String HIDDEN = "?".repeat(WIND_NAME.length());

    public enum GateTarget {
        NONE,
        CONVERT,
        FILL,
        NOT_LIT,
        WRONG_DIMENSION
    }

    public WindTabletItem(Properties properties) {
        super(properties);
    }

    @Override
    public @Nullable ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        // 不是储存物品：不会被别的法杖当电池抽
        return new MRUItemStorage(stack, MAX_MRU);
    }

    // 同原作 DummyCore MathUtils.pixelatedTextureSize：先夹到门槛，按 float 算百分比再乘长度、截断
    public static int revealed(int points, int threshold) {
        int length = WIND_NAME.length();
        if (threshold <= 0) {
            return length;
        }
        int current = Math.max(0, Math.min(points, threshold));
        float percent = (float) current / threshold * 100F;
        return Math.min(length, (int) (percent / 100F * length));
    }

    public static String revealedName(int points, int threshold) {
        int shown = revealed(points, threshold);
        return WIND_NAME.substring(0, shown) + HIDDEN.substring(shown);
    }

    public static boolean attuned(Player player) {
        return nameRevealed(player) && WindWishes.count(player) >= WindWishes.required();
    }

    public static boolean nameRevealed(Player player) {
        return revealed(WindAffinity.points(player), ECWind.Config.tabletPoints()) >= WIND_NAME.length();
    }

    public static GateTarget classify(Level level, BlockPos clicked, Direction face, HoannaPortalShape[] shapeOut) {
        BlockState state = level.getBlockState(clicked);
        boolean hoanna = ECHoanna.isHoanna(level);
        if (state.is(Blocks.NETHER_PORTAL)) {
            if (hoanna || level.dimension() != Level.OVERWORLD) {
                return GateTarget.WRONG_DIMENSION;
            }
            HoannaPortalShape shape = HoannaPortalShape.findNetherPortal(level, clicked, state.getValue(NetherPortalBlock.AXIS)).orElse(null);
            if (shape == null) {
                return GateTarget.NOT_LIT;
            }
            shapeOut[0] = shape;
            return GateTarget.CONVERT;
        }
        if (!hoanna && level.dimension() != Level.OVERWORLD) {
            return GateTarget.NONE;
        }
        BlockPos inside = clicked.relative(face);
        BlockState insideState = level.getBlockState(inside);
        if (!HoannaPortalShape.isEmpty(insideState) || HoannaPortalShape.isPortal(insideState)) {
            return GateTarget.NONE;
        }
        Direction.Axis preferred = face.getAxis().isHorizontal() ? face.getAxis() : Direction.Axis.X;
        HoannaPortalShape shape = HoannaPortalShape.findEmptyShape(level, inside, preferred).orElse(null);
        if (shape == null) {
            return GateTarget.NONE;
        }
        shapeOut[0] = shape;
        return hoanna ? GateTarget.FILL : GateTarget.NOT_LIT;
    }

    // 成功返回 CONSUME，原版 item_used_on_block 进度才会触发
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        HoannaPortalShape[] shapeOut = new HoannaPortalShape[1];
        GateTarget target = classify(level, context.getClickedPos(), context.getClickedFace(), shapeOut);
        if (target == GateTarget.NONE) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(context.getPlayer() instanceof ServerPlayer player) || !ECProtection.isRealPlayer(player)) {
            return InteractionResult.FAIL;
        }
        if (target == GateTarget.WRONG_DIMENSION) {
            say(player, "message.essentialcraft5.wind_tablet.wrong_dimension");
            return InteractionResult.FAIL;
        }
        // 开关关掉只挡主世界换门；海纳尔里补空框照样放行（修回程门，已经在海纳尔的人不能被困住）
        if (!ECHoannaPortal.Config.portalEnabledIn(level) || ECHoanna.level(player.server) == null) {
            say(player, "message.essentialcraft5.hoanna.disabled");
            return InteractionResult.FAIL;
        }
        if (!attuned(player)) {
            if (target == GateTarget.NOT_LIT) {
                // 好感不够的人点一个空框：什么都不说（石板对他还只是一块石板）
                return InteractionResult.PASS;
            }
            if (nameRevealed(player)) {
                say(player, "message.essentialcraft5.wind_tablet.need_wishes", WindWishes.count(player), WindWishes.required());
            } else {
                say(player, "message.essentialcraft5.wind_tablet.no_response");
            }
            return InteractionResult.FAIL;
        }
        if (target == GateTarget.NOT_LIT) {
            say(player, "message.essentialcraft5.wind_tablet.not_lit");
            return InteractionResult.FAIL;
        }
        ItemStack stack = context.getItemInHand();
        int cost = ECWind.Config.tabletPortalMRU();
        if (!MRUDrain.canAfford(player, stack, cost)) {
            say(player, "message.essentialcraft5.wind_tablet.no_mru", cost);
            return InteractionResult.FAIL;
        }
        HoannaPortalShape shape = shapeOut[0];
        List<BlockPos> cells = shape.cells();
        BlockState portal = ECHoannaPortal.HOANNA_PORTAL.get().portalState(shape.axis(), false);
        ECProtection.CaptureResult result = ECProtection.captureGuarded(player, level, context.getClickedFace(), List.of(), () -> {
            for (BlockPos cell : cells) {
                level.setBlock(cell, portal, 18);
            }
            return true;
        });
        if (!result.is(ECProtection.CaptureResult.Outcome.ALLOWED)) {
            if (result.rejected()) {
                player.displayClientMessage(Component.translatable("message.essentialcraft5.no_permission").withStyle(ChatFormatting.RED), true);
            }
            return InteractionResult.FAIL;
        }
        HoannaPortalPlacer.stabilize(level, cells);
        MRUDrain.playerUseMRU(player, stack, cost);
        level.playSound(null, cells.get(cells.size() / 2), SoundEvents.PORTAL_TRIGGER, SoundSource.BLOCKS, 1.0F, 0.6F);
        say(player, target == GateTarget.FILL ? "message.essentialcraft5.wind_tablet.filled" : "message.essentialcraft5.wind_tablet.opened");
        return InteractionResult.CONSUME;
    }

    private static void say(Player player, String key, Object... args) {
        player.displayClientMessage(Component.translatable(key, args).withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC), true);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        stack.getCapability(ECCapabilities.MRU_ITEM).ifPresent(handler ->
                tooltip.add(Component.translatable("tooltip.essentialcraft5.mru", handler.getMRU(), handler.getMaxMRU())
                        .withStyle(ChatFormatting.GRAY)));
        // 客户端只有本人的玩家数据：看的是自己的好感（原作同样取 Minecraft.getMinecraft().player）
        Player viewer = level != null && level.isClientSide
                ? DistExecutor.<Player>unsafeCallWhenOn(Dist.CLIENT, () -> WindClient::localPlayer)
                : null;
        int points = viewer == null ? 0 : WindAffinity.points(viewer);
        tooltip.add(Component.translatable("tooltip.essentialcraft5.wind_tablet.name").withStyle(ChatFormatting.DARK_AQUA));
        tooltip.add(Component.literal(revealedName(points, ECWind.Config.tabletPoints())).withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC));
        int required = WindWishes.required();
        if (required > 0) {
            int wishes = viewer == null ? 0 : WindWishes.count(viewer);
            tooltip.add(Component.translatable("tooltip.essentialcraft5.wind_tablet.wishes", Math.min(wishes, required), required)
                    .withStyle(wishes >= required ? ChatFormatting.AQUA : ChatFormatting.DARK_AQUA));
        }
        tooltip.add(Component.translatable("tooltip.essentialcraft5.wind_tablet.gate_hint", ECWind.Config.tabletPortalMRU())
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    /** 耐久（MRU）变化不触发重新举起的动画（原作 ItemMRUGeneric 只在换物品时触发） */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !oldStack.is(newStack.getItem());
    }

    @Override
    public List<ItemStack> creativeVariants() {
        ItemStack empty = new ItemStack(this);
        ItemStack full = new ItemStack(this);
        full.getCapability(ECCapabilities.MRU_ITEM).ifPresent(handler -> handler.setMRU(MAX_MRU));
        return List.of(empty, full);
    }
}
