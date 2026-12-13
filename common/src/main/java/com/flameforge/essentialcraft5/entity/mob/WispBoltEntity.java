package com.flameforge.essentialcraft5.entity.mob;

import com.flameforge.essentialcraft5.entity.mob.ElementalWispEntity.Element;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECWildMobs;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public class WispBoltEntity extends WildMobBolt {

    public static final int LIFETIME = 60;
    public static final float SPEED = 0.9F;
    public static final float FALLBACK_DAMAGE = 3F;

    private static final EntityDataAccessor<Byte> DATA_ELEMENT = SynchedEntityData.defineId(WispBoltEntity.class, EntityDataSerializers.BYTE);

    public WispBoltEntity(EntityType<? extends WispBoltEntity> type, Level level) {
        super(type, level);
    }

    public WispBoltEntity(Level level, LivingEntity shooter, Element element) {
        super(ECWildMobs.WISP_BOLT.get(), level, shooter);
        entityData.set(DATA_ELEMENT, (byte) element.ordinal());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_ELEMENT, (byte) 0);
    }

    public Element getElement() {
        return Element.byIndex(entityData.get(DATA_ELEMENT));
    }

    @Override
    protected int lifetime() {
        return LIFETIME;
    }

    @Override
    protected void hitLiving(LivingEntity target, @Nullable Entity owner) {
        float damage = FALLBACK_DAMAGE;
        if (owner instanceof LivingEntity shooter && shooter.getAttribute(Attributes.ATTACK_DAMAGE) != null) {
            damage = (float) shooter.getAttributeValue(Attributes.ATTACK_DAMAGE);
        }
        if (target.hurt(ECDamageTypes.mobBolt(this, owner), damage)) {
            ElementalWispEntity.applyElementHit(target, getElement(), getDeltaMovement(), owner);
        }
    }

    @Override
    protected void trail() {
        level().addParticle(new DustParticleOptions(getElement().rgb(), 1.1F), getX(), getY() + getBbHeight() * 0.5D, getZ(), 0D, 0D, 0D);
    }

    @Override
    protected void burst() {
        for (int i = 0; i < 8; i++) {
            level().addParticle(new DustParticleOptions(getElement().rgb(), 1F), getX(), getY() + getBbHeight() * 0.5D, getZ(),
                    (random.nextDouble() - 0.5D) * 0.3D, (random.nextDouble() - 0.5D) * 0.3D, (random.nextDouble() - 0.5D) * 0.3D);
        }
    }
}
