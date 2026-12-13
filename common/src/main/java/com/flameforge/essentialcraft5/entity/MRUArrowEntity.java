package com.flameforge.essentialcraft5.entity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

// 怪物的弹射物不碰场景：碰到方块就散掉，不插在方块上、不调 onProjectileHit，飞过的方块一律不触发
// 同步间隔用原版箭的 20 刻，原作每刻同步，客户端本来就自己模拟弹道
public class MRUArrowEntity extends AbstractArrow {

    public static final int LIFETIME = 60;
    // 同雪球的 3
    private static final byte EVENT_FIZZLE = 3;

    public MRUArrowEntity(EntityType<? extends MRUArrowEntity> type, Level level) {
        super(type, level);
        this.pickup = Pickup.DISALLOWED;
    }

    public MRUArrowEntity(EntityType<? extends MRUArrowEntity> type, Level level, LivingEntity shooter) {
        super(type, shooter, level, ItemStack.EMPTY, null);
        this.pickup = Pickup.DISALLOWED;
    }

    @Override
    public void tick() {
        super.tick();
        if (isRemoved()) {
            return;
        }
        if (!level().isClientSide && tickCount > LIFETIME) {
            discard();
        }
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return canHitTarget(entity) && super.canHitEntity(entity);
    }

    public static boolean canHitTarget(Entity entity) {
        return entity instanceof LivingEntity && !(entity instanceof ArmorStand);
    }

    // 不调父类：父类会调方块的 onProjectileHit，还会把箭插在方块上
    @Override
    protected void onHitBlock(BlockHitResult hit) {
        setDeltaMovement(hit.getLocation().subtract(getX(), getY(), getZ()));
        if (level().isClientSide) {
            return;
        }
        playSound(getHitGroundSoundEvent(), 1.0F, 1.2F / (random.nextFloat() * 0.2F + 0.9F));
        level().broadcastEntityEvent(this, EVENT_FIZZLE);
        discard();
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_FIZZLE) {
            return;
        }
        super.handleEntityEvent(id);
    }

    @Override
    protected void checkInsideBlocks() {
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected ItemStack getPickupItem() {
        return ItemStack.EMPTY;
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return ItemStack.EMPTY;
    }
}
