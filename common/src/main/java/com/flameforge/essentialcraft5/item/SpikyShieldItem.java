package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.item.ember.InlayEvents;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.List;

// 原作 if (playerUseMRU(2000)) {} 后面跟的是独立的块，没有 MRU 也能免费举盾；现在够 2000 才举得起来，同魔力护盾。
// 原作只打 EntityMob；1.20 按 Enemy 算，史莱姆、恶魂、幻翼、潜影贝也算。
public class SpikyShieldItem extends MagicalShieldItem {

    /** 举满后的花费（原作 playerUseMRU(…, 100)） */
    public static final int SPIKE_COST = 100;
    /** 对每个敌对生物的伤害（原作 12F） */
    public static final float SPIKE_DAMAGE = 12F;
    /** 原作框 (x±5, y±2, z±5) */
    public static final double RANGE_H = 5D;
    public static final double RANGE_V = 2D;

    public SpikyShieldItem(Properties properties) {
        super(properties);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!level.isClientSide && entity instanceof Player player && MRUDrain.playerUseMRU(player, stack, SPIKE_COST)) {
            spike(level, player);
        }
        return stack;
    }

    // 这圈伤害包在 InlayEvents.notWeaponHit 里：不然副手举盾、主手拿嵌刻剑，范围里每只各触发一次余烬嵌刻
    public static int spike(Level level, Player player) {
        AABB box = new AABB(player.getX() - RANGE_H, player.getY() - RANGE_V, player.getZ() - RANGE_H,
                player.getX() + RANGE_H, player.getY() + RANGE_V, player.getZ() + RANGE_H);
        DamageSource source = player.damageSources().playerAttack(player);
        int hit = 0;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box, e -> e instanceof Enemy && e.isAlive() && e != player)) {
            if (InlayEvents.notWeaponHit(() -> target.hurt(source, SPIKE_DAMAGE))) {
                hit++;
            }
        }
        return hit;
    }

    @Override
    protected void addUsage(ItemStack stack, List<Component> tooltip) {
        super.addUsage(stack, tooltip);
        tooltip.add(usage("tooltip.essentialcraft5.spiky_shield.spike", (int) SPIKE_DAMAGE, SPIKE_COST));
    }
}
