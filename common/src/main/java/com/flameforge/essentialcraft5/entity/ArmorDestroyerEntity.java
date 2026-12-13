package com.flameforge.essentialcraft5.entity;

import com.flameforge.essentialcraft5.item.armor.IMRUShieldArmor;
import com.flameforge.essentialcraft5.item.armor.MRUShield;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.registry.ECHologram;
import com.flameforge.essentialcraft5.registry.ECMaterials;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// 护盾盔甲扣不起 MRU 时照常扣耐久，不然魔力防护没充电反倒比充了电划算；磨损按原价扣，单价里已经算了同调阶的降价，再打折就叠过头了
// 撞到方块不调 onProjectileHit：标靶会出红石、钟会响、饰纹陶罐会碎
public class ArmorDestroyerEntity extends ThrowableItemProjectile {

    public static final int WEAR = 5;
    public static final int LIFETIME = 100;
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private boolean showroomKeep;

    public ArmorDestroyerEntity(EntityType<? extends ArmorDestroyerEntity> type, Level level) {
        super(type, level);
    }

    private ArmorDestroyerEntity(Level level, HologramEntity owner) {
        super(ECHologram.ARMOR_DESTROYER.get(), owner, level);
    }

    @Nullable
    public static ArmorDestroyerEntity shoot(ServerLevel level, HologramEntity owner, Player target, float speed, float inaccuracy) {
        ArmorDestroyerEntity destroyer = new ArmorDestroyerEntity(level, owner);
        Vec3 aim = target.getEyePosition().subtract(destroyer.position());
        destroyer.shoot(aim.x, aim.y, aim.z, speed, inaccuracy);
        return level.addFreshEntity(destroyer) && !destroyer.isRemoved() ? destroyer : null;
    }

    @Override
    protected Item getDefaultItem() {
        return ECMaterials.MAGICAL_SLAG.get();
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || isRemoved()) {
            return;
        }
        Entity owner = getOwner();
        if (!showroomKeep && (tickCount >= LIFETIME || !(owner instanceof HologramEntity hologram) || hologram.isRemoved()
                || hologram.isDeadOrDying())) {
            discard();
        }
    }

    // 要停在半空拍飞行中的样子，还得另外清速度、关重力
    public void setShowroomKeep(boolean keep) {
        this.showroomKeep = keep;
    }

    // 客户端没有名单，一律穿过
    public boolean isTargetFor(Entity entity) {
        return entity instanceof Player player && getOwner() instanceof HologramEntity hologram && hologram.isSkillTarget(player);
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return isTargetFor(entity) && super.canHitEntity(entity);
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!level().isClientSide && !isRemoved()) {
            level().playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_BREAK, SoundSource.HOSTILE, 0.3F, 2F);
            discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (!level().isClientSide && result.getEntity() instanceof Player player && isTargetFor(player)) {
            wear(player);
        }
    }

    // 不调父类：父类会调方块的 onProjectileHit
    @Override
    protected void onHitBlock(BlockHitResult result) {
    }

    public static void wear(Player player) {
        damage(player, EquipmentSlot.MAINHAND);
        damage(player, EquipmentSlot.OFFHAND);
        for (EquipmentSlot slot : ARMOR) {
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            ArmorItem.Type type = typeOf(slot);
            ItemStack shielded = type == null ? null : MRUShield.wornPiece(player, type);
            if (shielded != null && shielded.getItem() instanceof IMRUShieldArmor armor) {
                long cost = (long) WEAR * Math.max(0, armor.mruPerDamage(shielded));
                if (!MRUDrain.playerUseMRUExact(player, shielded, (int) Math.min(Integer.MAX_VALUE, cost))) {
                    damage(player, slot);
                }
            } else {
                damage(player, slot);
            }
        }
    }

    private static void damage(Player player, EquipmentSlot slot) {
        ItemStack stack = player.getItemBySlot(slot);
        if (!stack.isEmpty() && stack.isDamageableItem()) {
            stack.hurtAndBreak(WEAR, player, p -> p.broadcastBreakEvent(slot));
        }
    }

    @Nullable
    private static ArmorItem.Type typeOf(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> ArmorItem.Type.HELMET;
            case CHEST -> ArmorItem.Type.CHESTPLATE;
            case LEGS -> ArmorItem.Type.LEGGINGS;
            case FEET -> ArmorItem.Type.BOOTS;
            default -> null;
        };
    }

    @Override
    public boolean canChangeDimensions() {
        return false;
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }
}
