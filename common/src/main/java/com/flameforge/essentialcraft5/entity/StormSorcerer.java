package com.flameforge.essentialcraft5.entity;

import com.flameforge.essentialcraft5.data.ECModifierIds;
import com.flameforge.essentialcraft5.entity.mob.ECMonster;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECWildMobs;
import com.flameforge.essentialcraft5.util.ECLightning;
import com.flameforge.essentialcraft5.util.SpawnOrigin;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.ToDoubleFunction;
import net.minecraft.resources.ResourceLocation;

// 只在自然刷出时掷：刷怪蛋、刷怪笼、风之号角、指令出来的不会变成风暴术士；老存档的 type 0~2 照旧
// 生命、护甲用固定 id 的修饰符挂在基础值上，读档先摘再挂，不叠两层
public final class StormSorcerer {

    public static final ResourceLocation HEALTH_ID = ECModifierIds.STORM_SORCERER_HEALTH;
    public static final ResourceLocation ARMOR_ID = ECModifierIds.STORM_SORCERER_ARMOR;
    public static final double LIGHTNING_RANGE = 16D;
    public static final double LIGHTNING_HEIGHT = 3D;

    private static final List<ToDoubleFunction<WindMageEntity>> CHANCE_MULTIPLIERS = new CopyOnWriteArrayList<>();

    private StormSorcerer() {
    }

    public static void addChanceMultiplier(ToDoubleFunction<WindMageEntity> multiplier) {
        CHANCE_MULTIPLIERS.add(multiplier);
    }

    public static void removeChanceMultiplier(ToDoubleFunction<WindMageEntity> multiplier) {
        CHANCE_MULTIPLIERS.remove(multiplier);
    }

    public static double chance(@Nullable WindMageEntity mage, boolean hoanna, boolean thundering) {
        double chance = hoanna ? ECWildMobs.Config.stormHoannaChance() : thundering ? ECWildMobs.Config.stormThunderChance() : 0D;
        if (mage != null) {
            for (ToDoubleFunction<WindMageEntity> multiplier : CHANCE_MULTIPLIERS) {
                chance *= multiplier.applyAsDouble(mage);
            }
        }
        return Mth.clamp(chance, 0D, 1D);
    }

    public static boolean roll(WindMageEntity mage, ServerLevelAccessor level, RandomSource random) {
        return roll(mage, ECHoanna.isHoanna(level.getLevel()), level.getLevel().isThundering(), random);
    }

    // 海纳尔、打雷由调用方给：测试不去动全局天气
    public static boolean roll(WindMageEntity mage, boolean hoanna, boolean thundering, RandomSource random) {
        SpawnOrigin.Origin origin = SpawnOrigin.of(mage);
        if (origin != SpawnOrigin.Origin.NATURAL && origin != SpawnOrigin.Origin.EVENT) {
            return false;
        }
        double chance = chance(mage, hoanna, thundering);
        return chance > 0D && random.nextDouble() < chance;
    }

    // 先按 id 摘掉再挂，读档时不会叠两层；读档传 refill = false，生命照存档
    public static void applyModifiers(WindMageEntity mage, boolean storm, boolean refill) {
        AttributeInstance health = mage.getAttribute(Attributes.MAX_HEALTH);
        AttributeInstance armor = mage.getAttribute(Attributes.ARMOR);
        if (health != null) {
            health.removeModifier(HEALTH_ID);
            double extra = ECWildMobs.Config.stormHealth() - health.getBaseValue();
            if (storm && extra != 0D) {
                health.addPermanentModifier(new AttributeModifier(HEALTH_ID, extra, AttributeModifier.Operation.ADD_VALUE));
            }
        }
        if (armor != null) {
            armor.removeModifier(ARMOR_ID);
            double extra = ECWildMobs.Config.stormArmor();
            if (storm && extra != 0D) {
                armor.addPermanentModifier(new AttributeModifier(ARMOR_ID, extra, AttributeModifier.Operation.ADD_VALUE));
            }
        }
        if (refill && storm) {
            mage.setHealth(mage.getMaxHealth());
        } else if (mage.getHealth() > mage.getMaxHealth()) {
            mage.setHealth(mage.getMaxHealth());
        }
    }

    public static StormGustEntity shootGust(WindMageEntity mage, LivingEntity target) {
        StormGustEntity gust = new StormGustEntity(mage.level(), mage);
        double dx = target.getX() - mage.getX();
        double dy = target.getY(0.5D) - gust.getY();
        double dz = target.getZ() - mage.getZ();
        gust.shoot(dx, dy, dz, StormGustEntity.SPEED, 14 - mage.level().getDifficulty().getId() * 4);
        mage.level().addFreshEntity(gust);
        mage.playSound(ECWildMobs.STORM_GUST_SHOOT.get(), 1F, 1F);
        return gust;
    }

    public static void aiTick(WindMageEntity mage) {
        if (mage.lightningCooldown > 0) {
            mage.lightningCooldown--;
            return;
        }
        LivingEntity target = mage.getTarget();
        if (mage.strikeAt != null || target == null || ECWildMobs.Config.stormLightningDamage() <= 0D) {
            return;
        }
        if (mage.distanceToSqr(target) <= LIGHTNING_RANGE * LIGHTNING_RANGE && mage.getSensing().hasLineOfSight(target)
                && ECMonster.isSkillTarget(mage, target)) {
            mark(mage, target);
        }
    }

    public static boolean mark(WindMageEntity mage, LivingEntity target) {
        if (!(mage.level() instanceof ServerLevel level) || !ECMonster.isSkillTarget(mage, target) || ECWildMobs.Config.stormLightningDamage() <= 0D) {
            return false;
        }
        mage.strikeAt = target.position();
        mage.strikeTimer = ECWildMobs.Config.stormLightningWarning();
        mage.lightningCooldown = ECWildMobs.Config.stormLightningCooldown();
        level.playSound(null, target.getX(), target.getY(), target.getZ(), ECWildMobs.STORM_MARK.get(), SoundSource.HOSTILE, 1F, 1F);
        warn(level, mage.strikeAt);
        return true;
    }

    // 实体每刻调，NoAI 的也照走；死亡动画那 20 刻里这道雷也作废
    public static void tickStrike(WindMageEntity mage) {
        if (mage.strikeAt == null || !(mage.level() instanceof ServerLevel level)) {
            return;
        }
        if (!mage.isAlive()) {
            mage.strikeAt = null;
            return;
        }
        if (--mage.strikeTimer > 0) {
            if (mage.strikeTimer % 4 == 0) {
                warn(level, mage.strikeAt);
            }
            return;
        }
        Vec3 at = mage.strikeAt;
        mage.strikeAt = null;
        strike(mage, level, at);
    }

    public static int strike(WindMageEntity mage, ServerLevel level, Vec3 at) {
        ECLightning.visual(level, at);
        float damage = (float) ECWildMobs.Config.stormLightningDamage();
        double radius = ECWildMobs.Config.stormLightningRadius();
        AABB box = new AABB(at.x - radius, at.y - LIGHTNING_HEIGHT, at.z - radius, at.x + radius, at.y + LIGHTNING_HEIGHT, at.z + radius);
        int hit = 0;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                living -> horizontalDistSq(living.position(), at) <= radius * radius && ECMonster.isSkillTarget(mage, living))) {
            if (damage > 0F && target.hurt(ECDamageTypes.aberrantStrike(mage), damage)) {
                hit++;
            }
        }
        return hit;
    }

    private static double horizontalDistSq(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return dx * dx + dz * dz;
    }

    private static void warn(ServerLevel level, Vec3 at) {
        double radius = ECWildMobs.Config.stormLightningRadius();
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI * 2D / 12D;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x + Math.cos(a) * radius, at.y + 0.1D, at.z + Math.sin(a) * radius,
                    1, 0D, 0D, 0D, 0D);
        }
    }

    @Nullable
    public static Vec3 pendingStrike(WindMageEntity mage) {
        return mage.strikeAt;
    }
}
