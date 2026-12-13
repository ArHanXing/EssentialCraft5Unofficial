package com.flameforge.essentialcraft5.corruption;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.CorruptionEffects;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.util.ECEntityRules;
import com.flameforge.essentialcraft5.util.ECLightning;
import com.flameforge.essentialcraft5.util.ECProtection;
import io.netty.buffer.Unpooled;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.RunningOnDifferentThreadException;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForgeMod;

import java.util.ArrayList;
import java.util.List;

// 和原作不同的地方是为了不毁东西、不绕过权限：药水类改成矩阵后遗症，牛奶、图腾清不掉；#13 爆炸不破坏方块。
// #15 只把闪电包发给看得见的玩家、不进世界：visualOnly 的闪电在服务端照样让铜块脱氧、给避雷针充能。
// 扣血按受害者当前最大生命的比例，原作的固定点数在整合包里不疼不痒；#10 走玩家右键那段代码，见 useMainHand。
// 温和版（gentle_effects，默认开）再收一档：#8 只乱快捷栏、#9 收进背包、#10 只挥手、#13 本人最多掉当前生命的一半。
public final class CorruptionBehaviors {

    /** 原作 PotionEffect(…, 400, 1, true, true)：20 秒 II 级，现在给成同样长、同样等级的后遗症 */
    public static final int DEBUFF_TICKS = 400;
    public static final int DEBUFF_LEVEL = 1;
    /** #13 的爆炸威力（原作 3，和苦力怕一样） */
    public static final float BLAST_POWER = 3F;
    /** #14、#15 着火几秒（原作 setFire(8)、onStruckByLightning） */
    static final int FIRE_SECONDS = 8;
    private CorruptionBehaviors() {
    }

    public static boolean tick(ServerPlayer player, IPlayerData data, CorruptionEffects.Effect effect, RandomSource random) {
        return random.nextFloat() <= CorruptionEffects.effectChance(effect) && trigger(player, data, effect);
    }

    // 跳过掷骰，只看条件；不看配置开关，调用方看
    public static boolean trigger(ServerPlayer player, IPlayerData data, CorruptionEffects.Effect effect) {
        if (!player.isAlive() || !condition(player, effect.index())) {
            return false;
        }
        if (speaks(effect.index())) {
            player.sendSystemMessage(Component.translatable(messageKey(effect)).withStyle(ChatFormatting.DARK_RED));
        }
        act(player, data, effect.index());
        return true;
    }

    // 原作不发话的四个；它们的 .message 键照样写了，界面拿来当说明时不会露出键名
    static boolean speaks(int index) {
        return index != 4 && index != 16 && index != 18 && index != 21;
    }

    /** #10「温和」时说的话（原作那句「你突然用了一下手里的东西」对不上「只挥一下手」） */
    public static final String TWITCH_MESSAGE_KEY = "corruption_effect." + EssentialCraft5.MODID + ".mind_10.message_gentle";

    public static String messageKey(CorruptionEffects.Effect effect) {
        return effect.index() == 10 && CorruptionEffects.gentleEffects() ? TWITCH_MESSAGE_KEY : effect.messageKey();
    }

    private static boolean condition(ServerPlayer player, int index) {
        Level level = player.level();
        return switch (index) {
            case 2 -> player.swinging;
            case 4 -> player.fallDistance > 0F;
            case 5 -> !Afflictions.has(player, Affliction.PARADOX);           // 已经在悖论里就不再给
            case 9, 10 -> !player.getMainHandItem().isEmpty();
            case 11 -> player.hurtTime > 0;                                   // 刚挨过打（半秒内）
            case 12 -> level.dimension() == Level.END;
            case 17 -> level.isNight() && !level.isRaining() && level.canSeeSky(eyeBlock(player))
                    && moonDamage(level.getMoonPhase()) > 0;
            case 18 -> Afflictions.has(player, Affliction.MRU_CORRUPTION);
            case 19 -> level.dimension() == Level.NETHER;
            case 20 -> level.dimension() == Level.OVERWORLD;
            case 21 -> level.isDay() && level.isRainingAt(eyeBlock(player));
            case 22 -> level.isDay() && !level.isRaining() && level.canSeeSky(eyeBlock(player));
            case 23 -> player.isEyeInFluidType(NeoForgeMod.WATER_TYPE.value());
            default -> index >= 0 && index < CorruptionEffects.ALL.size();
        };
    }

    private static void act(ServerPlayer player, IPlayerData data, int index) {
        switch (index) {
            case 0 -> Afflictions.give(player, Affliction.HEAVY_HANDS, DEBUFF_TICKS, DEBUFF_LEVEL);
            case 1 -> Afflictions.give(player, Affliction.WEAK_GRIP, DEBUFF_TICKS, DEBUFF_LEVEL);
            case 2 -> hurt(player, player.damageSources().cactus(), damageOf(player, index, 0));
            case 3 -> Afflictions.give(player, Affliction.LEADEN_LEGS, DEBUFF_TICKS, DEBUFF_LEVEL);
            case 4 -> player.fallDistance += 1F;
            case 5 -> {
                Afflictions.give(player, Affliction.PARADOX, Afflictions.PARADOX_TICKS, 0);
                CorruptionTicker.award(player, CorruptionTicker.STEP_PARADOX);
            }
            case 8 -> {
                if (CorruptionEffects.gentleEffects()) {
                    shuffleHotbar(player);
                } else {
                    shuffleMainInventory(player);
                }
            }
            case 9 -> {
                if (CorruptionEffects.gentleEffects()) {
                    stowMainHand(player);
                } else {
                    dropMainHand(player);
                }
            }
            case 10 -> {
                if (CorruptionEffects.gentleEffects()) {
                    twitch(player);
                } else {
                    useMainHand(player);
                }
            }
            case 11 -> {
                player.hurtTime = 0;
                player.invulnerableTime = 0;
            }
            case 12, 19, 20 -> hurt(player, player.damageSources().drown(), damageOf(player, index, 0));
            case 13 -> explode(player);
            case 14 -> burn(player);
            case 15 -> lightning(player);
            case 16 -> CorruptionEffects.addMatrixDamage(data, 1);
            case 17 -> hurt(player, player.damageSources().magic(), damageOf(player, index, player.level().getMoonPhase()));
            case 18 -> hurt(player, player.damageSources().magic(), damageOf(player, index, 0));
            case 21, 22, 23, 24 -> hurt(player, player.damageSources().wither(), damageOf(player, index, 0));
            default -> {
                // #6「你看见了死人」、#7「视野昏暗」：原作就只发一句话
            }
        }
    }

    public static float damageOf(LivingEntity entity, int index, int moonPhase) {
        return switch (index) {
            case 2 -> CorruptionEffects.HealthCost.HAND_BURN.of(entity);
            case 12, 19, 20 -> CorruptionEffects.HealthCost.SUFFOCATION.of(entity);
            case 13 -> CorruptionEffects.HealthCost.SELF_BLAST.of(entity);
            case 14 -> CorruptionEffects.HealthCost.BURNING.of(entity);
            case 15 -> CorruptionEffects.HealthCost.LIGHTNING.of(entity);
            case 17 -> moonlightDamage(entity.getMaxHealth(), moonPhase);
            case 18 -> CorruptionEffects.HealthCost.MRU_FAILURE.of(entity);
            case 21, 22, 24 -> CorruptionEffects.HealthCost.WITHERING.of(entity);
            case 23 -> CorruptionEffects.HealthCost.ACID_WATER.of(entity);
            default -> 0F;
        };
    }

    /**
     * 打自己一下。amount ≤ 0（比例配成 0）时不打：{@code hurt(0)} 照样会走一遍受击（受伤动画、把肩上的鹦鹉赶下来），没有意义。
     */
    private static void hurt(ServerPlayer player, DamageSource source, float amount) {
        if (amount > 0F) {
            player.hurt(source, amount);
        }
    }

    /** #17 满月那一夜原作的点数：{@link #moonDamage} ÷ 它 = 这一夜按满月的几分之几扣 */
    public static final int FULL_MOON_POINTS = 5;

    // 默认满月 37.5%、凸月 22.5%、弦月 15%、蛾眉月 7.5%、新月 0，按原作 5 / 3 / 2 / 1 / 0 点、每点 7.5% 换算
    public static float moonlightDamage(float maxHealth, int moonPhase) {
        return CorruptionEffects.HealthCost.MOONLIGHT.amount(maxHealth) * moonDamage(moonPhase) / FULL_MOON_POINTS;
    }

    // 月相公式和原作 (worldTime / 24000 % 8 + 8) % 8 一样
    public static int moonDamage(int moonPhase) {
        return switch (Math.floorMod(moonPhase, 8)) {
            case 0 -> 5;
            case 1, 7 -> 3;
            case 2, 6 -> 2;
            case 3, 5 -> 1;
            default -> 0;
        };
    }

    private static BlockPos eyeBlock(ServerPlayer player) {
        return BlockPos.containing(player.getX(), player.getEyeY(), player.getZ());
    }

    // 盔甲栏、副手、饰品槽、光标上的不动；改动随菜单的 broadcastChanges 同步
    static void shuffleMainInventory(ServerPlayer player) {
        if (player.isUsingItem()) {
            player.stopUsingItem();   // 正在吃的东西被换走了（原版下一 tick 也会自己停，这里先停，免得拿错东西）
        }
        NonNullList<ItemStack> items = player.getInventory().items;
        RandomSource random = player.getRandom();
        for (int i = items.size() - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            ItemStack swap = items.get(i);
            items.set(i, items.get(j));
            items.set(j, swap);
        }
        player.getInventory().setChanged();
    }

    static void shuffleHotbar(ServerPlayer player) {
        if (player.isUsingItem()) {
            player.stopUsingItem();
        }
        NonNullList<ItemStack> items = player.getInventory().items;
        RandomSource random = player.getRandom();
        int size = Inventory.getSelectionSize();
        for (int i = size - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            ItemStack swap = items.get(i);
            items.set(i, items.get(j));
            items.set(j, swap);
        }
        player.getInventory().setChanged();
    }

    // 东西一直在背包里，不经过掉落物，所以不发 ItemTossEvent
    static boolean stowMainHand(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        int selected = inventory.selected;
        if (!Inventory.isHotbarSlot(selected)) {
            return false;
        }
        ItemStack held = inventory.items.get(selected);
        if (held.isEmpty()) {
            return false;
        }
        if (player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND) {
            player.stopUsingItem();
        }
        int hotbar = Inventory.getSelectionSize();
        List<Integer> empty = new ArrayList<>();
        for (int i = hotbar; i < inventory.items.size(); i++) {
            if (inventory.items.get(i).isEmpty()) {
                empty.add(i);
            }
        }
        if (empty.isEmpty()) {
            for (int i = 0; i < hotbar; i++) {
                if (i != selected && inventory.items.get(i).isEmpty()) {
                    empty.add(i);
                }
            }
        }
        RandomSource random = player.getRandom();
        int target = empty.isEmpty()
                ? hotbar + random.nextInt(inventory.items.size() - hotbar)
                : empty.get(random.nextInt(empty.size()));
        ItemStack other = inventory.items.get(target);
        inventory.items.set(target, held);
        inventory.items.set(selected, other);
        inventory.setChanged();
        return true;
    }

    // 用 stopUsingItem 不用 releaseUsingItem：后者会走松手那一段，弓会把箭射出去、三叉戟会扔出去
    static void twitch(ServerPlayer player) {
        if (player.isUsingItem()) {
            player.stopUsingItem();
        }
        player.swing(InteractionHand.MAIN_HAND, true);
    }

    // 不直接调 drop(true)：它会把菜单里那一格的客户端副本当成已经扔掉，服务端主动扔时客户端收不到更新
    static void dropMainHand(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        ItemStack selected = inventory.getSelected();
        if (selected.isEmpty() || !selected.onDroppedByPlayer(player)) {
            return;
        }
        if (player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND) {
            player.stopUsingItem();
        }
        ItemStack removed = inventory.removeFromSelected(true);
        CommonHooks.onPlayerTossEvent(player, removed, true);
    }

    // 不直接调 gameMode.useItem，造一个真的 ServerboundUseItemPacket 交给 handleUseItem：混合端在那之前还要查睡觉死亡、限频、禁用物品和交互事件，直接调全跳过，领地保护也没了。
    // 包要从 FriendlyByteBuf 解出来，混合端只在这个构造器里给 timestamp 赋值，不然打乱限频计数；序号 0：客户端预测序号从 1 起，确认到 0 什么都不结束。
    // 混合端连接已断开时会抛 RunningOnDifferentThreadException，接住算没发作；resetLastActionTime 会刷新空闲计时，挂机的人平均每 17 分钟被动一下。
    // 上线前在混合端实测：别人领地里对方块、对空气各等一次发作应被拒，禁用的物品不被用，睡觉时不用。
    static void useMainHand(ServerPlayer player) {
        if (player.connection == null) {
            return;   // 还没连上 / 已经拆掉的玩家对象：没有「自己右键」这条路
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeEnum(InteractionHand.MAIN_HAND);
            buf.writeVarInt(0);
            // 带上玩家现在的朝向：handleUseItem 会按包里的朝向转人
            buf.writeFloat(player.getYRot());
            buf.writeFloat(player.getXRot());
            player.connection.handleUseItem(ServerboundUseItemPacket.STREAM_CODEC.decode(buf));
        } catch (RunningOnDifferentThreadException ignored) {
            // 混合端：连接已断开（或服务器正在停）时 ensureRunningOnSameThread 抛这个，这次不用
        } finally {
            buf.release();
        }
    }

    // 原版爆炸不伤爆炸本体，本人那一份由 selfBlast 补上
    static void explode(ServerPlayer player) {
        Vec3 center = player.position();
        ServerLevel level = player.serverLevel();
        boolean gentle = CorruptionEffects.gentleEffects();
        // 温和：驯服的动物、村民、起了名字 / 拴着的生物不在这次爆炸里（宠物死了就没了）；别的照常，攻击者照旧是本人。
        // 不管温和不温和，本人伤不到的玩家都不在这次爆炸里（blastMayHit）
        ECProtection.safeExplode(level, player, level.damageSources().explosion(player, player), center, BLAST_POWER,
                entity -> blastMayHit(player, entity, gentle));
        selfBlast(player, center, BLAST_POWER, gentle);
    }

    static boolean blastMayHit(LivingEntity entity) {
        return !ECEntityRules.isSpared(entity);
    }

    // PvP 关着时原版爆炸照样把别的玩家推开，所以本人伤不到的玩家不进这次爆炸
    public static boolean blastMayHit(ServerPlayer self, LivingEntity entity, boolean gentle) {
        if (entity instanceof Player other && other != self && !self.canHarmPlayer(other)) {
            return false;
        }
        return !gentle || blastMayHit(entity);
    }

    // 照原版 Explosion.explode() 里对单个实体的那一段，伤害改按最大生命的比例；
    // 伤害源不带攻击者，PvP 插件不会当成玩家打玩家拦下来。
    static float selfBlast(ServerPlayer player, Vec3 center, float power) {
        return selfBlast(player, center, power, false);
    }

    // 温和时掀起来的力道减半：贴脸原本会把人掀起五六格，残血时就摔死了。
    // 伤害被拦下时不掀人，这里的击退是自己加的，混合端「伤害取消就跳过击退」那段管不到它。
    static float selfBlast(ServerPlayer player, Vec3 center, float power, boolean gentle) {
        if (player.ignoreExplosion(null)) {
            return 0F;
        }
        double diameter = power * 2D;
        double distance = Math.sqrt(player.distanceToSqr(center)) / diameter;
        if (distance > 1D) {
            return 0F;
        }
        double dx = player.getX() - center.x;
        double dy = player.getEyeY() - center.y;
        double dz = player.getZ() - center.z;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length == 0D) {
            return 0F;   // 原版同样跳过
        }
        double impact = (1D - distance) * Explosion.getSeenPercent(center, player);
        float damage = selfBlastDamage(player.getMaxHealth(), impact, diameter);
        if (!(damage > 0F)) {
            return 0F;
        }
        DamageSource source = player.damageSources().explosion(null, null);
        boolean landed = gentle ? CappedHurt.hurtAtMostHalf(player, source, damage) : player.hurt(source, damage);
        if (landed && !(player.isCreative() && player.getAbilities().flying)) {
            double knockback = impact * (1D - player.getAttributeValue(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE)) * (gentle ? 0.5D : 1D);
            player.setDeltaMovement(player.getDeltaMovement().add(dx / length * knockback, dy / length * knockback, dz / length * knockback));
            player.hurtMarked = true;   // 把速度发给客户端（玩家的移动在客户端算）
        }
        return damage;
    }

    // 按原版爆炸伤害 ⌊(k² + k) / 2 × 7 × 直径 + 1⌋ 除以 k = 1 时的值打折，站在爆心时正好满额
    public static float selfBlastDamage(float maxHealth, double impact, double diameter) {
        double k = Math.max(0D, Math.min(1D, impact));
        double full = Math.floor(7D * diameter + 1D);
        double vanilla = Math.floor((k * k + k) / 2D * 7D * diameter + 1D);
        double damage = CorruptionEffects.HealthCost.SELF_BLAST.amount(maxHealth) * (vanilla / full);
        return damage > 0D && Double.isFinite(damage) ? (float) damage : 0F;
    }

    static void burn(ServerPlayer player) {
        player.igniteForSeconds(FIRE_SECONDS);
        hurt(player, player.damageSources().onFire(), CorruptionEffects.HealthCost.BURNING.of(player));
    }

    // thunderHit 扣的是闪电实体上的伤害，先改成按最大生命的比例；闪电实体不进世界，改它只影响这一下
    static void lightning(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        LightningBolt bolt = ECLightning.visual(level, player.position());
        if (bolt == null) {
            return;
        }
        float damage = CorruptionEffects.HealthCost.LIGHTNING.of(player);
        // 比例配成 0 时不打（同 hurt）：thunderHit 里照样 hurt(闪电, 0)，会走一遍受击、把肩上的鹦鹉赶下来
        if (damage > 0F) {
            bolt.setDamage(damage);
            player.thunderHit(level, bolt);
        }
        player.igniteForSeconds(FIRE_SECONDS);
    }
}
