package com.flameforge.essentialcraft5.entity.mob;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECMobFramework;
import com.flameforge.essentialcraft5.registry.ECTags;
import com.flameforge.essentialcraft5.util.ECDamageKinds;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.common.EventBusSubscriber;
import com.flameforge.essentialcraft5.event.damage.ECLivingHurtEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.function.Predicate;

// 在 ECLivingHurtEvent（护甲之前）里乘倍率，不覆盖 actuallyHurt，别的模组、护甲、附魔的先后照原版
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class MobWeakness {

    public static final TagKey<EntityType<?>> WEAK_TO_FIRE = ECTags.modEntity("weak_to_fire");
    public static final TagKey<EntityType<?>> WEAK_TO_FREEZING = ECTags.modEntity("weak_to_freezing");
    public static final TagKey<EntityType<?>> WEAK_TO_LIGHTNING = ECTags.modEntity("weak_to_lightning");
    public static final TagKey<EntityType<?>> WEAK_TO_MELEE = ECTags.modEntity("weak_to_melee");
    public static final TagKey<EntityType<?>> RESISTS_PROJECTILE = ECTags.modEntity("resists_projectile");

    private MobWeakness() {
    }

    public static float multiplier(Predicate<TagKey<EntityType<?>>> has, DamageSource source) {
        int weaknesses = 0;
        if (source.is(DamageTypeTags.IS_FIRE) && has.test(WEAK_TO_FIRE)) {
            weaknesses++;
        }
        if (source.is(DamageTypeTags.IS_FREEZING) && has.test(WEAK_TO_FREEZING)) {
            weaknesses++;
        }
        if (source.is(DamageTypeTags.IS_LIGHTNING) && has.test(WEAK_TO_LIGHTNING)) {
            weaknesses++;
        }
        if (ECDamageKinds.isMelee(source) && has.test(WEAK_TO_MELEE)) {
            weaknesses++;
        }
        boolean resists = ECDamageKinds.isProjectile(source) && has.test(RESISTS_PROJECTILE);
        if (weaknesses == 0 && !resists) {
            return 1F;
        }
        double result = Math.pow(ECMobFramework.Config.weakness(), weaknesses);
        if (resists) {
            result *= ECMobFramework.Config.resistance();
        }
        return (float) result;
    }

    public static float multiplier(LivingEntity entity, DamageSource source) {
        if (entity instanceof ECMonster monster) {
            return monster.weaknessMultiplier(source);
        }
        EntityType<?> type = entity.getType();
        return multiplier(type::is, source);
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onMobWeaknessHurt(ECLivingHurtEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        float factor = multiplier(entity, event.getSource());
        if (factor != 1F) {
            event.setAmount(event.getAmount() * factor);
        }
    }
}
