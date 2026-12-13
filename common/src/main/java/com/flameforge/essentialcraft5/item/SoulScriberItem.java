package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.entity.mob.ECMonster;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.util.ECProtection;
import com.flameforge.essentialcraft5.util.SpawnOrigin;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.common.SimpleTier;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 命中不掉耐久，同原作。精英、被别的怪叫来的帮手不收：叫来的什么都不掉，不然困住头目就能一直收魂。
// 快死的用 soul_capture 伤害再打一下，让它正常死亡：村民要在 die 里放开床、工作站、聚集点，原作 setDead 直接删，位置一直被占着。
// 数额 = 生命 + 伤害吸收 + 1，不用 Float.MAX_VALUE：别的模组乘倍率会乘出无穷。
// 横扫打到的不收：横扫只调 hurt，不经过 hurtEnemy。
public class SoulScriberItem extends SwordItem {

    // 恶魔交易池里的灵魂条目也按它核对
    public static final TagKey<EntityType<?>> SOUL_CAPTURABLE = TagKey.create(Registries.ENTITY_TYPE,
            EssentialCraft5.id("soul_capturable"));
    /** 原作 registerItemSimple 的耐久 */
    public static final int DURABILITY = 32;
    /** ⌊生命⌋ 不超过这个数就收魂（原作 {@code MathHelper.floor(getHealth()) <= 2}） */
    public static final int CAPTURE_HEALTH = 2;

    /** 木头的数值、只把耐久换成 32：TieredItem 构造时会拿等级的耐久盖掉 Properties 里设的 */
    private static final Tier TIER = new SimpleTier(Tiers.WOOD.getIncorrectBlocksForDrops(), DURABILITY, Tiers.WOOD.getSpeed(),
            Tiers.WOOD.getAttackDamageBonus(), Tiers.WOOD.getEnchantmentValue(), Tiers.WOOD::getRepairIngredient);

    public SoulScriberItem(Properties properties) {
        super(TIER, properties.attributes(createAttributes(Tiers.WOOD, 1, -2.4F)));
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        // 新怪的精英和普通的是同一种实体，标签分不开；别的新怪叫来的帮手也不收，和叫来的什么都不掉一个口径
        if (attacker.level().isClientSide || !ECProtection.isRealPlayer(attacker) || !target.getType().is(SOUL_CAPTURABLE) || ECMonster.isElite(target)
                || target instanceof ECMonster && SpawnOrigin.of(target) == SpawnOrigin.Origin.SUMMONED) {
            return false;
        }
        if (target.isDeadOrDying()) {
            dropSoul(target);
            return false;
        }
        if (Mth.floor(target.getHealth()) <= CAPTURE_HEALTH) {
            float finish = target.getHealth() + target.getAbsorptionAmount() + 1F;
            target.hurt(ECDamageTypes.soulCapture(attacker), finish);
            if (target.isDeadOrDying()) {
                dropSoul(target);
            }
        }
        return false;
    }

    @Override
    public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
    }

    // 在死亡结算之后生成，不受击杀不掉落影响
    private static void dropSoul(LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level)) {
            return;
        }
        ItemEntity soul = new ItemEntity(level, target.getX(), target.getY(), target.getZ(), CapturedSoulItem.of(target.getType(), 1));
        soul.setDefaultPickUpDelay();
        level.addFreshEntity(soul);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.essentialcraft5.soul_scriber").withStyle(ChatFormatting.GRAY));
    }
}
