package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.api.IMRUHandlerItem;
import com.flameforge.essentialcraft5.api.IMRUItemProvider;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.matrix.MatrixResonance;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.mru.MRUItemStorage;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECStaffs;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 叠加的效果封顶 weapon_max_effect_level 级：原作无限叠加，混沌之叉连砍几十下以后一刀秒杀，等级过 127 同步包的字节还会溢出。
// 冲刺只在客户端改自己的速度：玩家的移动由客户端说了算，服务端改了也不会同步给本人。
// 新版的 hurtEnemy 只在伤害真正生效后调用，不用再像原作那样看 hurtResistantTime。
public class MatrixWeaponItem extends SwordItem implements CreativeVariants, IMRUItemProvider {

    /** 每次命中的花费（原作 playerUseMRU(…, 250)） */
    public static final int HIT_COST = 250;
    /** 原作攻击速度修正 −2.4（同原版剑） */
    public static final float ATTACK_SPEED = -2.4F;
    public static final float CHAOS_FORK_SPEED = -2F;
    /** 右键冲刺要按住的刻数（原作 getMaxItemUseDuration） */
    public static final int DASH_TICKS = 32;
    /** 混沌之叉的挖掘疲劳、力量时长（原作 100 刻） */
    public static final int CHAOS_TICKS = 100;
    /** 冰冻重锤的缓慢时长（原作 1000 刻） */
    public static final int FROZEN_TICKS = 1000;
    /** 矩阵类型序号（IPlayerData#getMatrixType：0 中性、1 混沌、2 冰冻、3 魔力、4 暗影） */
    public static final int MATRIX_CHAOS = 1;
    public static final int MATRIX_FROZEN = 2;

    public enum Bonus {
        /** 神圣重锤：没有矩阵效果，也不能右键冲刺（原作没有覆盖右键） */
        NONE,
        CHAOS,
        FROZEN;

        /** 能不能右键冲刺（原作只有叉和冰锤覆盖了右键） */
        public boolean dashes() {
            return this != NONE;
        }
    }

    private final Bonus bonus;

    public MatrixWeaponItem(Tier tier, int attackModifier, float attackSpeed, Bonus bonus, Properties properties) {
        super(tier, properties.attributes(createAttributes(tier, attackModifier, attackSpeed))
                .component(DataComponents.UNBREAKABLE, new Unbreakable(false)));
        this.bonus = bonus;
    }

    public Bonus getBonus() {
        return bonus;
    }

    @Override
    public IMRUHandlerItem createMRUHandler(ItemStack stack) {
        return new MRUItemStorage(stack, MRUStaffItem.MAX_MRU);
    }

    @Override
    public boolean isDamageable(ItemStack stack) {
        return false;
    }

    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return !enchantment.is(Enchantments.UNBREAKING) && !enchantment.is(Enchantments.MENDING) && super.supportsEnchantment(stack, enchantment);
    }

    // 没有耐久的物品原版默认不能附魔；原作 isEnchantable 恒为 true
    @Override
    public boolean isEnchantable(ItemStack stack) {
        return true;
    }

    /** 只在服务端、伤害生效以后调用。不调 super（super 会扣耐久） */
    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof Player player) || !MRUDrain.playerUseMRU(player, stack, HIT_COST)) {
            return false;
        }
        IPlayerData data = PlayerDataEvents.get(player);
        int matrix = data == null ? 0 : data.getMatrixType();
        // 目标身上效果的等级上限 = weapon_max_effect_level + 相性级；目标是玩家时不加相性级，对玩家一律不放大
        int extra = target instanceof Player ? 0 : MatrixResonance.level(player);
        if (bonus == Bonus.CHAOS && matrix == MATRIX_CHAOS) {
            int previous = stackEffect(target, MobEffects.DIG_SLOWDOWN, CHAOS_TICKS, extra);
            // 给自己的力量仍封顶在 weapon_max_effect_level：力量挂在人身上，换别的武器照样吃，原作无限叠的毛病就出在这里
            int strength = Math.min(Math.max(previous, 0), ECStaffs.Config.weaponMaxLevel() - 1);
            attacker.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, CHAOS_TICKS, strength));
        } else if (bonus == Bonus.FROZEN && matrix == MATRIX_FROZEN) {
            stackEffect(target, MobEffects.MOVEMENT_SLOWDOWN, FROZEN_TICKS, extra);
        }
        return true;
    }

    public static int maxEffectLevel(int alignmentLevel) {
        return ECStaffs.Config.weaponMaxLevel() + Math.max(0, alignmentLevel);
    }

    private static int stackEffect(LivingEntity target, Holder<MobEffect> effect, int ticks, int alignmentLevel) {
        MobEffectInstance current = target.getEffect(effect);
        int previous = current == null ? -1 : current.getAmplifier();
        int cap = maxEffectLevel(alignmentLevel) - 1;
        target.addEffect(new MobEffectInstance(effect, ticks, Math.min(previous + 1, cap)));
        return Math.min(previous, cap);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return bonus.dashes() ? DASH_TICKS : 0;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return bonus.dashes() ? UseAnim.BOW : UseAnim.NONE;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (!bonus.dashes()) {
            return super.use(level, player, hand);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    /**
     * 按满以后朝视线冲刺。服务端按满时会发实体事件 9 让客户端也调一次这里（同吃东西），玩家的速度只有在客户端改才算数。
     */
    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (level.isClientSide && entity instanceof Player && bonus.dashes()) {
            Vec3 look = entity.getLookAngle();
            entity.setDeltaMovement(entity.getDeltaMovement().add(look));
            entity.hasImpulse = true;
        }
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        MRUStaffItem.mruTooltip(stack, tooltip);
        tooltip.add(MRUStaffItem.usage("tooltip.essentialcraft5.matrix_weapon.hit", HIT_COST));
        switch (bonus) {
            case CHAOS -> tooltip.add(MRUStaffItem.usage("tooltip.essentialcraft5.chaos_fork.bonus"));
            case FROZEN -> tooltip.add(MRUStaffItem.usage("tooltip.essentialcraft5.frozen_mace.bonus"));
            case NONE -> tooltip.add(MRUStaffItem.usage("tooltip.essentialcraft5.holy_mace.undead",
                    MatrixResonance.percent(ECStaffs.Config.holyMaceUndeadBonus())));
        }
        if (bonus.dashes()) {
            tooltip.add(MRUStaffItem.usage("tooltip.essentialcraft5.matrix_weapon.dash"));
        }
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !oldStack.is(newStack.getItem());
    }

    @Override
    public List<ItemStack> creativeVariants() {
        return MRUStaffItem.variants(this);
    }
}
