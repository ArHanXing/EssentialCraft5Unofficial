package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.HomewardCompassClient;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.matrix.MatrixRank;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.registry.ECEffects;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECHomewardCompass;
import com.flameforge.essentialcraft5.teleport.HomewardChannels;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

// 绑定写在 onItemUseFirst：它在原版物品冷却检查之前，冷却期间也能重绑（useOn 在冷却里不会被调用）；不潜行时直接放行，点箱子、门照常开。
// 绑定时探测点的那格上方（传送的落脚格），ALLOW 才写；进不了别人领地的人绑不进去，落脚格在建筑高度以外时只问点的那格。
// 起手只在服务端判，客户端返回 CONSUME、不自己进入使用状态，靠原版实体数据同步跟进：服务端拒绝时客户端不会卡在「举着」。
// 战斗锁的记录在 HomewardChannels，那里写了为什么不用原版的 lastHurtByMob；提示框按看的人自己的位置算价格。
public class HomewardCompassItem extends Item {

    public static final ResourceLocation BOUND_PREDICATE = EssentialCraft5.id("bound");
    // 点的那一格，传送时是脚下的地板
    public static final String TAG_HOME = "Home";
    public static final String READY_KEY = "essentialcraft5:homeward_ready_at";

    private static final String MSG = "message.essentialcraft5.homeward_compass.";
    public static final String MSG_BOUND = MSG + "bound";
    public static final String MSG_BIND_DENIED = MSG + "bind_denied";
    public static final String MSG_BIND_PENDING = MSG + "bind_pending";
    public static final String MSG_DISABLED = MSG + "disabled";
    public static final String MSG_UNBOUND = MSG + "unbound";
    public static final String MSG_NO_DIMENSION = MSG + "no_dimension";
    public static final String MSG_COOLDOWN = MSG + "cooldown";
    public static final String MSG_ANCHORED = MSG + "anchored";
    public static final String MSG_RIDING = MSG + "riding";
    public static final String MSG_COMBAT = MSG + "combat";
    public static final String MSG_CROSS_DISABLED = MSG + "cross_disabled";
    public static final String MSG_DENIED_DIMENSION = MSG + "denied_dimension";
    public static final String MSG_CHANNELING = MSG + "channeling";

    public record Home(ResourceKey<Level> dimension, BlockPos pos) {
    }

    public HomewardCompassItem(Properties properties) {
        super(properties);
    }

    @Nullable
    public static Home home(ItemStack stack) {
        CompoundTag tag = StackData.peekOrNull(stack);
        if (tag == null || !tag.contains(TAG_HOME, Tag.TAG_COMPOUND)) {
            return null;
        }
        CompoundTag home = tag.getCompound(TAG_HOME);
        ResourceLocation dimension = ResourceLocation.tryParse(home.getString("dim"));
        if (dimension == null || !home.contains("x", Tag.TAG_INT) || !home.contains("y", Tag.TAG_INT) || !home.contains("z", Tag.TAG_INT)) {
            return null;
        }
        return new Home(ResourceKey.create(Registries.DIMENSION, dimension), new BlockPos(home.getInt("x"), home.getInt("y"), home.getInt("z")));
    }

    public static boolean isBound(ItemStack stack) {
        return home(stack) != null;
    }

    public static void setHome(ItemStack stack, ResourceKey<Level> dimension, BlockPos pos) {
        CompoundTag home = new CompoundTag();
        home.putString("dim", dimension.location().toString());
        home.putInt("x", pos.getX());
        home.putInt("y", pos.getY());
        home.putInt("z", pos.getZ());
        StackData.edit(stack, d -> d.put(TAG_HOME, home));
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || !player.isSecondaryUseActive()) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        return bind(player, level, context.getClickedPos(), stack);
    }

    public static InteractionResult bind(Player player, Level level, BlockPos clicked, ItemStack stack) {
        BlockPos feet = clicked.above();
        BlockPos probe = level.isOutsideBuildHeight(feet) ? clicked : feet;
        ECProtection.Verdict verdict = ECProtection.check(player, level, probe, null);
        switch (verdict) {
            case ALLOW -> {
                setHome(stack, level.dimension(), clicked);
                level.playSound(null, clicked, SoundEvents.LODESTONE_COMPASS_LOCK, SoundSource.PLAYERS, 1F, 1F);
                player.displayClientMessage(Component.translatable(MSG_BOUND).withStyle(ChatFormatting.AQUA), true);
                return InteractionResult.CONSUME;
            }
            case DENY -> {
                player.displayClientMessage(Component.translatable(MSG_BIND_DENIED).withStyle(ChatFormatting.RED), true);
                return InteractionResult.FAIL;
            }
            default -> {
                player.displayClientMessage(Component.translatable(MSG_BIND_PENDING).withStyle(ChatFormatting.YELLOW), true);
                return InteractionResult.FAIL;
            }
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isSecondaryUseActive()) {
            return InteractionResultHolder.pass(stack);
        }
        if (level.isClientSide) {
            return InteractionResultHolder.consume(stack);
        }
        return tryStart(player, hand, stack) ? InteractionResultHolder.consume(stack) : InteractionResultHolder.fail(stack);
    }

    // 按住右键时客户端每 4 刻补发一次：已经在引导、在等目的地加载时再右键什么都不做
    public static boolean tryStart(Player player, InteractionHand hand, ItemStack stack) {
        ECHomewardCompass.Config.Values config = ECHomewardCompass.Config.values();
        if (!(player instanceof ServerPlayer serverPlayer) || !ECProtection.isRealPlayer(player)) {
            return false;
        }
        if (HomewardChannels.busy(serverPlayer)) {
            return true;
        }
        if (!config.enabled()) {
            return refuse(player, Component.translatable(MSG_DISABLED));
        }
        Home home = home(stack);
        if (home == null) {
            return refuse(player, Component.translatable(MSG_UNBOUND));
        }
        ServerLevel dest = serverPlayer.server.getLevel(home.dimension());
        if (dest == null) {
            return refuse(player, Component.translatable(MSG_NO_DIMENSION));
        }
        if (coolingDown(player)) {
            long left = Math.max(remainingTicks(player), 1L);
            return refuse(player, Component.translatable(MSG_COOLDOWN, (left + 19L) / 20L));
        }
        if (player.hasEffect(ECEffects.ANCHORED)) {
            return refuse(player, Component.translatable(MSG_ANCHORED));
        }
        if (player.isPassenger()) {
            return refuse(player, Component.translatable(MSG_RIDING));
        }
        if (player.isSleeping()) {
            return false;
        }
        int locked = HomewardChannels.combatLockLeft(serverPlayer, config.combatLockTicks());
        if (locked > 0) {
            return refuse(player, Component.translatable(MSG_COMBAT, (locked + 19) / 20));
        }
        ResourceKey<Level> from = player.level().dimension();
        if (!targetAllowed(from, home.dimension(), config)) {
            return refuse(player, Component.translatable(config.allowCrossDimension() ? MSG_DENIED_DIMENSION : MSG_CROSS_DISABLED));
        }
        if (!rankAllows(player, from, home.dimension())) {
            return refuse(player, MatrixRank.gateMessage(player, MatrixRank.Gate.HOANNA_PORTAL));
        }
        int price = cost(player.blockPosition(), home.pos(), from.equals(home.dimension()), config);
        if (!MRUDrain.canAfford(player, ItemStack.EMPTY, price)) {
            MRUStaffItem.tellNoMRU(player, price);
            return false;
        }
        if (!HomewardChannels.begin(serverPlayer, hand, home, dest)) {
            return false;
        }
        player.displayClientMessage(Component.translatable(MSG_CHANNELING).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return true;
    }

    private static boolean refuse(Player player, Component message) {
        player.displayClientMessage(message.copy().withStyle(ChatFormatting.RED), true);
        return false;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return ECHomewardCompass.Config.values().channelTicks();
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (level.isClientSide) {
            RandomSource random = entity.getRandom();
            for (int i = 0; i < 2; i++) {
                level.addParticle(ParticleTypes.PORTAL, entity.getRandomX(0.6D), entity.getRandomY() - 0.25D, entity.getRandomZ(0.6D),
                        (random.nextDouble() - 0.5D) * 2D, -random.nextDouble(), (random.nextDouble() - 0.5D) * 2D);
            }
            return;
        }
        if (entity instanceof ServerPlayer player) {
            HomewardChannels.onUseTick(player);
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!level.isClientSide && entity instanceof ServerPlayer player) {
            HomewardChannels.finish(player);
        }
        return stack;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!level.isClientSide && entity instanceof ServerPlayer player) {
            HomewardChannels.cancel(player);
        }
    }

    public static int cost(BlockPos from, BlockPos to, boolean sameDimension) {
        return cost(from, to, sameDimension, ECHomewardCompass.Config.values());
    }

    // 距离按格子坐标算，价格和站在格子里的哪个位置无关
    public static int cost(BlockPos from, BlockPos to, boolean sameDimension, ECHomewardCompass.Config.Values config) {
        if (!sameDimension) {
            return config.crossDimensionMru();
        }
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        long blocks = (long) Math.ceil(Math.sqrt(dx * dx + dz * dz));
        long price = (long) config.baseMru() + blocks * config.mruPerBlock();
        return (int) Math.min(price, config.maxMruSameDimension());
    }

    public static boolean targetAllowed(ResourceKey<Level> from, ResourceKey<Level> to) {
        return targetAllowed(from, to, ECHomewardCompass.Config.values());
    }

    // 拒绝表按 ResourceLocation 解析后比较，写 the_nether 和 minecraft:the_nether 一样
    public static boolean targetAllowed(ResourceKey<Level> from, ResourceKey<Level> to, ECHomewardCompass.Config.Values config) {
        if (from.equals(to)) {
            return true;
        }
        if (!config.allowCrossDimension()) {
            return false;
        }
        for (String entry : config.deniedTargetDimensions()) {
            ResourceLocation id = ResourceLocation.tryParse(entry);
            if (to.location().equals(id)) {
                return false;
            }
        }
        return true;
    }

    // 海纳尔从 denied_target_dimensions 里拿掉以后，传进海纳尔同样要过 MatrixRank.mayEnterHoanna；出去、同维度不判
    public static boolean rankAllows(Player player, ResourceKey<Level> from, ResourceKey<Level> to) {
        return from.equals(to) || !ECHoanna.isHoanna(to) || ECHoanna.isHoanna(from) || MatrixRank.mayEnterHoanna(player);
    }

    public static boolean coolingDown(Player player) {
        return player.getCooldowns().isOnCooldown(ECHomewardCompass.HOMEWARD_COMPASS.get()) || remainingTicks(player) > 0L;
    }

    public static long remainingTicks(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(READY_KEY)) {
            return 0L;
        }
        return Math.max(0L, persisted.getLong(READY_KEY) - player.level().getGameTime());
    }

    // 持久数据里记到期刻，重进游戏不清；同时加物品冷却给客户端画遮罩
    public static void startCooldown(Player player, int ticks) {
        if (ticks <= 0) {
            return;
        }
        setReadyAt(player, player.level().getGameTime() + ticks);
        player.getCooldowns().addCooldown(ECHomewardCompass.HOMEWARD_COMPASS.get(), ticks);
    }

    public static void setReadyAt(Player player, long gameTime) {
        CompoundTag root = player.getPersistentData();
        CompoundTag persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        persisted.putLong(READY_KEY, gameTime);
        root.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    public static void clearReady(Player player) {
        CompoundTag root = player.getPersistentData();
        if (root.contains(Player.PERSISTED_NBT_TAG)) {
            root.getCompound(Player.PERSISTED_NBT_TAG).remove(READY_KEY);
        }
    }

    public static void restoreCooldown(Player player) {
        if (player.level().isClientSide || !player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).contains(READY_KEY)) {
            return;
        }
        long remaining = remainingTicks(player);
        if (remaining > 0L) {
            player.getCooldowns().addCooldown(ECHomewardCompass.HOMEWARD_COMPASS.get(), (int) Math.min(Integer.MAX_VALUE, remaining));
        } else {
            clearReady(player);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Level level = context.level();
        ECHomewardCompass.Config.Values config = ECHomewardCompass.Config.values();
        Home home = home(stack);
        if (home == null) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.homeward_compass.unbound").withStyle(ChatFormatting.GRAY));
        } else {
            BlockPos pos = home.pos();
            BlockPos viewer = level == null || !FMLEnvironment.dist.isClient() ? null : HomewardCompassClient.viewerPosition();
            if (level != null && viewer != null && level.dimension().equals(home.dimension())) {
                double dx = pos.getX() - viewer.getX();
                double dz = pos.getZ() - viewer.getZ();
                long distance = (long) Math.ceil(Math.sqrt(dx * dx + dz * dz));
                tooltip.add(Component.translatable("tooltip.essentialcraft5.homeward_compass.home_here", pos.getX(), pos.getY(), pos.getZ(),
                        distance, cost(viewer, pos, true, config)).withStyle(ChatFormatting.GRAY));
            } else if (level != null && !targetAllowed(level.dimension(), home.dimension(), config)) {
                tooltip.add(Component.translatable("tooltip.essentialcraft5.homeward_compass.home_denied", pos.getX(), pos.getY(), pos.getZ(),
                        home.dimension().location().toString()).withStyle(ChatFormatting.GRAY));
            } else {
                tooltip.add(Component.translatable("tooltip.essentialcraft5.homeward_compass.home_other", pos.getX(), pos.getY(), pos.getZ(),
                        home.dimension().location().toString(), config.crossDimensionMru()).withStyle(ChatFormatting.GRAY));
            }
        }
        tooltip.add(MRUStaffItem.usage("tooltip.essentialcraft5.homeward_compass.bind"));
        tooltip.add(MRUStaffItem.usage("tooltip.essentialcraft5.homeward_compass.use", HoloDecoyProjectorItem.seconds(config.channelTicks())));
        tooltip.add(MRUStaffItem.usage("tooltip.essentialcraft5.homeward_compass.rules", HoloDecoyProjectorItem.seconds(config.combatLockTicks())));
        tooltip.add(MRUStaffItem.usage("tooltip.essentialcraft5.homeward_compass.cooldown",
                minutes(config.cooldownTicks()), minutes(config.crossDimensionCooldownTicks())));
    }

    static String minutes(int ticks) {
        double value = ticks / 1200D;
        if (value == Math.rint(value)) {
            return Long.toString((long) value);
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
