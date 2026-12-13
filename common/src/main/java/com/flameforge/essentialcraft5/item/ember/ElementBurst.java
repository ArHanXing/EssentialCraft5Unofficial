package com.flameforge.essentialcraft5.item.ember;

import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.item.attunement.AttunementConfig;
import com.flameforge.essentialcraft5.item.attunement.AttunementFamily;
import com.flameforge.essentialcraft5.item.attunement.GearAoe;
import com.flameforge.essentialcraft5.item.attunement.GearCaps;
import com.flameforge.essentialcraft5.item.attunement.GearGrowthConfig;
import com.flameforge.essentialcraft5.item.attunement.GearStatSheet;
import com.flameforge.essentialcraft5.network.GearFx;
import com.flameforge.essentialcraft5.network.S2CGearFxPacket;
import com.flameforge.essentialcraft5.registry.ECGearSounds;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.DoubleSupplier;

// 火的百分比伤害每个目标封顶 fire_cap，首领也封：血很厚、又不算首领的怪按百分比会打出几百
public final class ElementBurst {

    public static final double KNOCKBACK = 0.8D;
    public static final int SPEED_TICKS = 40;
    public static final int FIRE_SECONDS = 3;
    // 只用来让 PvP、领地判一次，见 reachesPlayer
    public static final float PLAYER_PROBE_DAMAGE = 0.5F;

    private static final Map<UUID, Long> READY = new HashMap<>();
    @Nullable
    private static volatile DoubleSupplier testRoll;

    private ElementBurst() {
    }

    public static void setTestRoll(@Nullable DoubleSupplier roll) {
        testRoll = roll;
    }

    public static void clearCooldowns() {
        READY.clear();
    }

    public static boolean unlocked(ItemStack stack) {
        AttunementFamily family = AttunementFamily.of(stack);
        return family != null && family.id().equals(GearStatSheet.EMBER_SWORD) && Attunement.stage(stack) >= GearGrowthConfig.burstStage();
    }

    @Nullable
    public static ForgedSwordData.Element onHit(ItemStack stack, LivingEntity target, ServerPlayer player, ForgedSwordData.Element primary) {
        // 假玩家（机械手、自动攻击方块）不放范围技：伤害会记在认不出是谁的假玩家头上
        if (!unlocked(stack) || !ECProtection.isRealPlayer(player)) {
            return null;
        }
        long now = now(player);
        long cooldown = Math.max(0, GearGrowthConfig.burstCooldown());
        Long ready = READY.get(player.getUUID());
        // 刻数是服务器从启动起数的：单人退出再进存档时内置服务端从 0 重数，旧记录会比「现在 + 冷却」还远，当成过期
        if (ready != null && now < ready && ready - now <= cooldown) {
            return null;
        }
        DoubleSupplier override = testRoll;
        double roll = override != null ? override.getAsDouble() : player.getRandom().nextDouble();
        if (!(roll < GearGrowthConfig.burstChance())) {
            return null;
        }
        READY.put(player.getUUID(), now + cooldown);
        ForgedSwordData.Element element = primary;
        if (element == ForgedSwordData.Element.COMBINED) {
            List<ForgedSwordData.Element> single = ForgedSwordData.Element.SINGLE;
            element = single.get(player.getRandom().nextInt(single.size()));
        }
        burst(player, target, element);
        return element;
    }

    public static void burst(ServerPlayer player, LivingEntity target, ForgedSwordData.Element element) {
        Vec3 center = target.position();
        List<LivingEntity> targets = GearAoe.targets(player, center, GearGrowthConfig.burstRadius(), GearGrowthConfig.burstMaxTargets());
        int ticks = Math.max(0, GearGrowthConfig.burstDebuffTicks());
        switch (element) {
            case FIRE -> {
                for (LivingEntity hit : targets) {
                    double damage = GearGrowthConfig.burstFireDamage();
                    if (!GearCaps.isBoss(hit)) {
                        damage += hit.getMaxHealth() * GearGrowthConfig.burstFirePercent() / 100D;
                    }
                    if (GearAoe.hit(player, hit, (float) damage, (float) GearGrowthConfig.burstFireCap())) {
                        hit.setSecondsOnFire(FIRE_SECONDS);
                    }
                }
            }
            case WATER -> {
                for (LivingEntity hit : targets) {
                    int scaled = hit instanceof Player ? (int) Math.round(ticks * Math.max(0D, AttunementConfig.pvpEffectScale())) : ticks;
                    if (scaled > 0 && reachesPlayer(player, hit)) {
                        hit.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, scaled, 1), player);
                        hit.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, scaled, 0), player);
                    }
                }
            }
            case EARTH -> {
                if (ticks > 0) {
                    player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, ticks, 0));
                }
                for (LivingEntity hit : targets) {
                    GearAoe.hit(player, hit, (float) GearGrowthConfig.burstQuakeDamage());
                }
            }
            case AIR -> {
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, SPEED_TICKS, 1));
                for (LivingEntity hit : targets) {
                    if (!reachesPlayer(player, hit)) {
                        continue;
                    }
                    double dx = center.x - hit.getX();
                    double dz = center.z - hit.getZ();
                    if (dx * dx + dz * dz < 1.0E-4D) {
                        dx = player.getX() - hit.getX();
                        dz = player.getZ() - hit.getZ();
                    }
                    hit.knockback(KNOCKBACK, dx, dz);
                    if (hit instanceof ServerPlayer) {
                        // 玩家的速度由客户端说了算，不标记的话服务端改的击退会被下一个移动包盖掉
                        hit.hurtMarked = true;
                    }
                }
            }
            case COMBINED -> {
            }
        }
        ServerLevel level = player.serverLevel();
        S2CGearFxPacket.sendAround(level, GearFx.ELEMENT_BURST, target, center, ForgedSwordData.Element.SINGLE.indexOf(element));
        ECGearSounds.play(level, center, ECGearSounds.ELEMENT_BURST, SoundSource.PLAYERS, 0.9F, 1F);
    }

    // 水、风不造成伤害，先对玩家过一下极小的伤害，被 PvP 开关、领地、混合端插件拦下的就不挂效果、不击退。
    // 不用 0 伤害探测：纯 Forge 对玩家的 0 伤害到不了 LivingHurtEvent。
    private static boolean reachesPlayer(ServerPlayer player, LivingEntity hit) {
        return !(hit instanceof Player) || GearAoe.hit(player, hit, PLAYER_PROBE_DAMAGE);
    }

    private static long now(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        return server != null ? server.getTickCount() : player.level().getGameTime();
    }
}
