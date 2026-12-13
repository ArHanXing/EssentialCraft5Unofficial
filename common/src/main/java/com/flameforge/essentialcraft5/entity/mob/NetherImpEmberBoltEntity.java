package com.flameforge.essentialcraft5.entity.mob;

import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECNetherEndMobs;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.Fireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// 盔甲架、展示框、画、船、矿车、末影水晶直接穿过去：打碎它们就是在动玩家的东西
public class NetherImpEmberBoltEntity extends Fireball {

    // 约 3 秒，速度上来以后够飞 30 多格
    public static final int LIFETIME = 60;
    private static final String TAG_DAMAGE = "damage";

    private float damage = (float) ECNetherEndMobs.Config.IMP_DEFAULTS.boltDamage();

    public NetherImpEmberBoltEntity(EntityType<? extends NetherImpEmberBoltEntity> type, Level level) {
        super(type, level);
    }

    // 方向不用归一，父类按长度换成每刻 0.1 的加速度
    public NetherImpEmberBoltEntity(Level level, LivingEntity shooter, double dx, double dy, double dz, float damage) {
        super(ECNetherEndMobs.IMP_EMBER_BOLT.get(), shooter, new Vec3(dx, dy, dz), level);
        this.damage = damage;
        setPos(shooter.getX(), shooter.getEyeY() - 0.15D, shooter.getZ());
        setItem(new ItemStack(Items.FIRE_CHARGE));
    }

    public float damage() {
        return damage;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && isAlive() && tickCount > LIFETIME) {
            fizzle();
        }
    }

    // 物品贴图本身就是一团火
    @Override
    protected boolean shouldBurn() {
        return false;
    }

    @Override
    protected ParticleOptions getTrailParticle() {
        return ParticleTypes.SMALL_FLAME;
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (!(target instanceof LivingEntity) || target instanceof ArmorStand || target instanceof NetherImpEntity) {
            return false;
        }
        return super.canHitEntity(target);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (level().isClientSide || !(result.getEntity() instanceof LivingEntity target)) {
            return;
        }
        Entity owner = getOwner();
        DamageSource source = ECDamageTypes.mobBolt(this, owner);
        float before = target.getHealth() + target.getAbsorptionAmount();
        boolean hurt = target.hurt(source, damage);
        int burn = ECNetherEndMobs.Config.imp().burnSeconds();
        if (hurt && burn > 0 && target.isAlive() && target.getHealth() + target.getAbsorptionAmount() < before) {
            target.igniteForSeconds(burn);
        }
        if (hurt && owner instanceof LivingEntity && level() instanceof ServerLevel server) {
            EnchantmentHelper.doPostAttackEffects(server, target, source);
        }
    }

    // 不调父类的 BlockState.onProjectileHit：标靶会改信号、钟会响、紫颂花和滴水石锥会碎，都算动了方块
    @Override
    protected void onHitBlock(BlockHitResult result) {
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!level().isClientSide) {
            fizzle();
        }
    }

    private void fizzle() {
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.SMOKE, getX(), getY(), getZ(), 4, 0.08D, 0.08D, 0.08D, 0.01D);
            server.playSound(null, getX(), getY(), getZ(), ECNetherEndMobs.SOUND_EMBER_FIZZLE.get(), SoundSource.HOSTILE, 0.4F,
                    1F + (random.nextFloat() - 0.5F) * 0.2F);
        }
        discard();
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    // 绊线、压力板、下界 / 末地传送门都从原版的 entityInside 触发，整个不跑
    @Override
    protected void checkInsideBlocks() {
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }

    @Override
    public boolean canUsePortal(boolean allowPassengers) {
        return false;
    }

    /** 不换世界：换过去的那份按 UUID 找不到小鬼，伤害不带攻击者，寿命还从头数 */
    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat(TAG_DAMAGE, damage);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains(TAG_DAMAGE)) {
            damage = Math.max(0F, tag.getFloat(TAG_DAMAGE));
        }
    }
}
