package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.api.IMRUHandlerItem;
import com.flameforge.essentialcraft5.api.IMRUItemProvider;
import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.item.attunement.AttunementConfig;
import com.flameforge.essentialcraft5.item.attunement.AttunementFamily;
import com.flameforge.essentialcraft5.item.attunement.AttunementStageLines;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.gun.LensEffects;
import com.flameforge.essentialcraft5.item.ember.EmberEffect;
import com.flameforge.essentialcraft5.item.ember.ForgedSwordData;
import com.flameforge.essentialcraft5.item.ember.ForgedSwordData.Element;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.mru.MRUItemStorage;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.util.ECEntityRules;
import com.flameforge.essentialcraft5.util.ECLightning;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.common.ItemAbilities;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// 余烬加成按 max_ember_damage 封顶，默认等于不封顶，PvP 服可以调低；锻造数据存不封顶的余烬，改了上限旧剑跟着变。
// 引雷不生成闪电实体（原作真闪电会劈到持剑人、点火、把村民和苦力怕变掉）；劈前清目标的受伤冷却，劈完把速度放回，只留近战的击退。
// 反噬不带攻击者，写成玩家攻击的话 PvP 关着时就失效；水的右键在已有生命恢复时不刷新、不扣，不然连点等于无限回血。
// 格挡要物品声明 ItemAbilities.SHIELD_BLOCK；对别的玩家的同调倍数只多给 (倍数 − 1) × pvp_effect_scale，给自己的不打折。
public class ForgedElementalSwordItem extends SwordItem implements CreativeVariants, AttunementStageLines, IMRUItemProvider {

    /** 每次命中 / 右键的花费（原作 playerUseMRU(…, 50)） */
    public static final int COST = 50;
    /** 原作攻击速度修正 −2.4（同原版剑） */
    public static final float ATTACK_SPEED = -2.4F;
    /** 按住右键的最长时间（原作 getMaxItemUseDuration） */
    public static final int USE_DURATION = 72_000;
    /** 余烬加成的理论最大值：最好的四种（酸蚀、混沌、阴燃、燃烧）6 对合计；也是封顶配置的上限和默认值 */
    public static final int MAX_EMBER_DAMAGE = 36;
    /** 余烬伤害 + 主元素最多 36 + 8，留点余量；属性表按这个下标缓存 */
    private static final int MAX_CACHED_DAMAGE = 64;
    // 用原版的 BASE_ATTACK_DAMAGE_ID：同调按阶加的攻击并进这一条
    public static final ResourceLocation ATTACK_MODIFIER_ID = BASE_ATTACK_DAMAGE_ID;

    public static final int PRIMARY_DEBUFF_TICKS = 40;
    public static final int PRIMARY_AIR_TICKS = 50;
    public static final int PRIMARY_FIRE_SECONDS = 5;

    public static final float LIGHTNING_DAMAGE = 5F;
    public static final int LIGHTNING_FIRE_SECONDS = 8;
    public static final int LIGHTNING_FIRE_RESISTANCE_TICKS = 60;
    public static final int LIGHTNING_COOLDOWN = 40;
    public static final float BACKLASH_DAMAGE = 2F;

    public static final int USE_FIRE_RESISTANCE_TICKS = 50;
    public static final int USE_IGNITE_SECONDS = 2;
    public static final int USE_REGENERATION_TICKS = 50;
    public static final int USE_RESISTANCE_TICKS = 40;
    public static final int USE_AIR_TICKS = 30;

    private final ItemAttributeModifiers[] modifierCache = new ItemAttributeModifiers[MAX_CACHED_DAMAGE + 1];

    // 假玩家持剑时在世界 tick 里查，所以用并发表
    private static final Map<UUID, Long> LIGHTNING_READY = new ConcurrentHashMap<>();

    // 属性只在换装时重算（collectEquipmentChanges 比的是物品本身），改了上限，拿在手上的剑要切换一下才更新
    public static final class Config {

        public static final double DEFAULT_STAGE1_DURATION = 2D;
        public static final double DEFAULT_STAGE2_EMBER_COST = 0.5D;
        public static final double DEFAULT_STAGE2_EMBER_DURATION = 1.5D;

        public record StageValues(double stage1Duration, double stage2EmberCost, double stage2EmberDuration) {
        }

        public static final StageValues STAGE_DEFAULTS = new StageValues(DEFAULT_STAGE1_DURATION, DEFAULT_STAGE2_EMBER_COST, DEFAULT_STAGE2_EMBER_DURATION);

        private static ModConfigSpec.IntValue maxEmberDamage;
        private static ModConfigSpec.DoubleValue stage1Duration;
        private static ModConfigSpec.DoubleValue stage2EmberCost;
        private static ModConfigSpec.DoubleValue stage2EmberDuration;
        // 各测试共用一个服务器，设了要在同一段同步代码里用完、在 finally 里清掉
        @Nullable
        private static volatile Integer testMaxEmberDamage;
        @Nullable
        private static volatile StageValues testStageValues;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("ember_sword");
            maxEmberDamage = builder.comment("Ember Elemental Sword: cap on the attack damage bonus from ember pairs. The best combination adds up to 36, so 36 means no cap. "
                                    + "Swords already held update after switching away and back.",
                            "余烬元素剑：余烬组合给的攻击伤害加成最多算多少。最好的组合合计 36，填 36 等于不封顶。已经拿在手上的剑要切换一下才更新")
                    .defineInRange("max_ember_damage", MAX_EMBER_DAMAGE, 0, MAX_EMBER_DAMAGE);
            stage1Duration = builder.comment("Attunement stage 1: duration multiplier for the primary element's on-hit effect and the right-click effect. "
                                    + "Against other players only (multiplier - 1) x general.attunement.pvp_effect_scale is added. The Verdict Blade always uses it.",
                            "同调 1 阶：主元素命中、右键效果的时长倍数。挂在别的玩家身上时只多给 (倍数 − 1) × general.attunement.pvp_effect_scale。裁决之刃一直按它算")
                    .defineInRange("stage1_duration_multiplier", DEFAULT_STAGE1_DURATION, 1D, 10D);
            stage2EmberCost = builder.comment("Attunement stage 2: MRU cost multiplier for the ember on-hit effects (50 MRU at stage 0-1, rounded up). 0 = free.",
                            "同调 2 阶：余烬命中效果的 MRU 花费倍数（0~1 阶是 50 MRU，向上取整）；0 = 不花")
                    .defineInRange("stage2_ember_cost_multiplier", DEFAULT_STAGE2_EMBER_COST, 0D, 1D);
            stage2EmberDuration = builder.comment("Attunement stage 2: duration multiplier for the ember on-hit effects. Against other players only "
                                    + "(multiplier - 1) x general.attunement.pvp_effect_scale is added.",
                            "同调 2 阶：余烬命中效果的时长倍数。挂在别的玩家身上时只多给 (倍数 − 1) × general.attunement.pvp_effect_scale")
                    .defineInRange("stage2_ember_duration_multiplier", DEFAULT_STAGE2_EMBER_DURATION, 1D, 10D);
            builder.pop();
        }

        public static int maxEmberDamage() {
            Integer test = testMaxEmberDamage;
            return test != null ? test : ECConfig.get(maxEmberDamage);
        }

        public static void setTestMaxEmberDamage(@Nullable Integer value) {
            testMaxEmberDamage = value;
        }

        public static StageValues stageValues() {
            StageValues test = testStageValues;
            if (test != null) {
                return test;
            }
            if (stage1Duration == null) {
                return STAGE_DEFAULTS;
            }
            return new StageValues(ECConfig.get(stage1Duration), ECConfig.get(stage2EmberCost), ECConfig.get(stage2EmberDuration));
        }

        // 同一段同步代码里设、测、置回 null
        public static void setTestStageValues(@Nullable StageValues values) {
            testStageValues = values;
        }
    }

    public ForgedElementalSwordItem(Properties properties) {
        super(ElementalTier.ELEMENTAL, properties.stacksTo(1).component(DataComponents.UNBREAKABLE, new Unbreakable(false)));
    }

    @Override
    public IMRUHandlerItem createMRUHandler(ItemStack stack) {
        return new MRUItemStorage(stack, MRUStaffItem.MAX_MRU);
    }

    // 0 MRU，同原作新建的 ItemStack
    public ItemStack forged(ForgedSwordData data) {
        ItemStack stack = new ItemStack(this);
        data.writeTo(stack);
        return stack;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return super.isFoil(stack) || Attunement.hasGlint(stack);
    }

    // 原作 setMaxDamage(0)；耐久条靠构造时挂的不可破坏组件藏掉，没有耐久也就附不上耐久、经验修补
    @Override
    public boolean isDamageable(ItemStack stack) {
        return false;
    }

    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return !enchantment.is(Enchantments.UNBREAKING) && !enchantment.is(Enchantments.MENDING) && super.supportsEnchantment(stack, enchantment);
    }

    /** 原作 isEnchantable 恒为 true（没有耐久的物品原版默认不能附魔） */
    @Override
    public boolean isEnchantable(ItemStack stack) {
        return true;
    }

    // 构造时不能挂修饰组件：组件非空时不会来问这里
    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        int damage = ForgedSwordData.read(stack).map(ForgedElementalSwordItem::attackBonus).orElse(0);
        return modifiers(Math.max(0, damage));
    }

    public static int emberBonus(ForgedSwordData data) {
        return Math.min(data.emberDamage(), Config.maxEmberDamage());
    }

    public static int attackBonus(ForgedSwordData data) {
        return data.primary().damage() + emberBonus(data);
    }

    // 别的模组只按物品取默认属性时，看到的是没锻造的剑
    @Override
    @SuppressWarnings("deprecation")
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        return modifiers(0);
    }

    protected ItemAttributeModifiers modifiers(int damage) {
        if (damage > MAX_CACHED_DAMAGE) {
            return build(damage);
        }
        ItemAttributeModifiers cached = modifierCache[damage];
        if (cached == null) {
            cached = build(damage);
            modifierCache[damage] = cached;
        }
        return cached;
    }

    private static ItemAttributeModifiers build(int damage) {
        return ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_ID, damage, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_ID, ATTACK_SPEED, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .build();
    }

    // 不调 super，super 会扣耐久
    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (attacker.level().isClientSide || !(attacker instanceof Player player)) {
            return true;
        }
        Optional<ForgedSwordData> forged = ForgedSwordData.read(stack);
        if (forged.isEmpty()) {
            return true;
        }
        ForgedSwordData data = forged.get();
        applyPrimary(stack, data.primary(), target, player, primaryDurationMultiplier(stack));
        Set<EmberEffect> effects = data.effects();
        if (!effects.isEmpty()) {
            int cost = emberCost(stack);
            if (cost <= 0 || MRUDrain.playerUseMRU(player, stack, cost)) {
                double multiplier = emberDurationMultiplier(stack);
                for (EmberEffect effect : effects) {
                    applyEmber(effect, target, player, multiplier);
                }
            }
        }
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            // 满阶觉醒：元素爆发（只认余烬剑家族，裁决之刃不继承）
            com.flameforge.essentialcraft5.item.ember.ElementBurst.onHit(stack, target, serverPlayer, data.primary());
        }
        return true;
    }

    @Override
    public net.minecraft.network.chat.Component getName(ItemStack stack) {
        return com.flameforge.essentialcraft5.item.attunement.AttunementLook.name(stack, super.getName(stack));
    }


    public double primaryDurationMultiplier(ItemStack stack) {
        return Attunement.stage(stack) >= 1 ? Config.stageValues().stage1Duration() : 1D;
    }

    public double emberCostMultiplier(ItemStack stack) {
        return Attunement.stage(stack) >= 2 ? Config.stageValues().stage2EmberCost() : 1D;
    }

    public double emberDurationMultiplier(ItemStack stack) {
        return Attunement.stage(stack) >= 2 ? Config.stageValues().stage2EmberDuration() : 1D;
    }

    public int emberCost(ItemStack stack) {
        double multiplier = emberCostMultiplier(stack);
        return multiplier > 0D ? (int) Math.ceil(COST * Math.min(1D, multiplier) - 1.0E-9D) : 0;
    }

    public static int targetTicks(int base, double multiplier, LivingEntity target) {
        double factor = multiplier;
        if (factor > 1D && target instanceof Player) {
            factor = 1D + (factor - 1D) * AttunementConfig.pvpEffectScale();
        }
        return (int) Math.round(base * Math.max(0D, factor));
    }

    public static int selfTicks(int base, double multiplier) {
        return (int) Math.round(base * Math.max(0D, multiplier));
    }

    // 火按整秒，原版只认整秒；提示框按打怪写，打玩家的折扣不展开
    public static int primaryTicks(Element primary, double multiplier) {
        return switch (primary) {
            case FIRE -> 20 * Math.max(1, Math.round(selfTicks(PRIMARY_FIRE_SECONDS * 20, multiplier) / 20F));
            case WATER, EARTH -> selfTicks(PRIMARY_DEBUFF_TICKS, multiplier);
            case AIR -> selfTicks(PRIMARY_AIR_TICKS, multiplier);
            case COMBINED -> 0;
        };
    }

    // 和 applySecondary 同一算法
    public static int useTicks(Element secondary, double multiplier) {
        return switch (secondary) {
            case FIRE -> selfTicks(USE_FIRE_RESISTANCE_TICKS, multiplier);
            case WATER -> selfTicks(USE_REGENERATION_TICKS, multiplier);
            case EARTH -> selfTicks(USE_RESISTANCE_TICKS, multiplier);
            case AIR -> selfTicks(USE_AIR_TICKS, multiplier);
            case COMBINED -> 0;
        };
    }

    // 和 applyEmber 同一算法
    public int emberTicks(ItemStack stack) {
        return selfTicks(EmberEffect.DURATION, emberDurationMultiplier(stack));
    }

    @Override
    @Nullable
    public Component attunementStageLine(ItemStack stack, int stage) {
        Config.StageValues values = Config.stageValues();
        return switch (stage) {
            case 1 -> Component.translatable("tooltip.essentialcraft5.attunement.ember_sword.stage_1",
                    AttunementStageLines.number(values.stage1Duration()));
            case 2 -> values.stage2EmberCost() > 0D
                    ? Component.translatable("tooltip.essentialcraft5.attunement.ember_sword.stage_2",
                    AttunementStageLines.percent(Math.min(1D, values.stage2EmberCost())), AttunementStageLines.number(values.stage2EmberDuration()))
                    : Component.translatable("tooltip.essentialcraft5.attunement.ember_sword.stage_2.free",
                    AttunementStageLines.number(values.stage2EmberDuration()));
            default -> null;
        };
    }

    private static void applyPrimary(ItemStack stack, Element primary, LivingEntity target, Player player, double multiplier) {
        if (primary == Element.COMBINED || !MRUDrain.playerUseMRU(player, stack, COST)) {
            return;
        }
        switch (primary) {
            case FIRE -> target.igniteForSeconds(Math.max(1, Math.round(targetTicks(PRIMARY_FIRE_SECONDS * 20, multiplier, target) / 20F)));
            case WATER -> {
                int ticks = targetTicks(PRIMARY_DEBUFF_TICKS, multiplier, target);
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, ticks, 0), player);
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 0), player);
            }
            case EARTH -> {
                int ticks = targetTicks(PRIMARY_DEBUFF_TICKS, multiplier, target);
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, ticks, 0), player);
                target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, ticks, 0), player);
            }
            case AIR -> {
                int ticks = selfTicks(PRIMARY_AIR_TICKS, multiplier);
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ticks, 0));
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, ticks, 0));
            }
            default -> {
            }
        }
    }

    // 剑和余烬嵌刻共用，扣费由调用方做，引雷间隔也共用；嵌刻不吃剑的同调阶
    public static void applyEmber(EmberEffect effect, LivingEntity target, Player player) {
        applyEmber(effect, target, player, 1D);
    }

    // 只改持续时间：吸血量、反噬伤害、引雷不变
    public static void applyEmber(EmberEffect effect, LivingEntity target, Player player, double multiplier) {
        int onTarget = targetTicks(EmberEffect.DURATION, multiplier, target);
        int onSelf = selfTicks(EmberEffect.DURATION, multiplier);
        switch (effect) {
            case SLOWNESS -> debuff(target, player, MobEffects.MOVEMENT_SLOWDOWN, onTarget, 0);
            case GREATER_SLOWNESS -> debuff(target, player, MobEffects.MOVEMENT_SLOWDOWN, onTarget, 1);
            case POISON -> debuff(target, player, MobEffects.POISON, onTarget, 0);
            case GREATER_POISON -> debuff(target, player, MobEffects.POISON, onTarget, 1);
            case DAMAGE_SELF -> player.hurt(ECDamageTypes.emberBacklash(player.level()), BACKLASH_DAMAGE);
            case LIGHTNING -> strike(target, player);
            case LIFESTEAL -> player.heal(1F);
            case GREATER_LIFESTEAL -> player.heal(3F);
            case WEAKNESS -> debuff(target, player, MobEffects.WEAKNESS, onTarget, 0);
            case STRENGTH -> player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, onSelf, 0));
            case SPEED -> player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, onSelf, 0));
            case GREATER_SPEED -> player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, onSelf, 1));
            case GREATER_HUNGER -> debuff(target, player, MobEffects.HUNGER, onTarget, 1);
            case CORROSION -> LensEffects.corrode(target, player, onTarget);
            case DISPEL -> LensEffects.dispelOne(target);
        }
    }

    private static void debuff(LivingEntity target, Player source, Holder<MobEffect> effect, int ticks, int amplifier) {
        target.addEffect(new MobEffectInstance(effect, ticks, amplifier), source);
    }

    // 目标已经死了不劈，不白占间隔
    static boolean strike(LivingEntity target, Player player) {
        if (!(player.level() instanceof ServerLevel level) || !target.isAlive()) {
            return false;
        }
        long now = level.getGameTime();
        if (!lightningReady(player.getUUID(), now)) {
            return false;
        }
        LIGHTNING_READY.put(player.getUUID(), now + LIGHTNING_COOLDOWN);
        ECLightning.visual(level, target.position());
        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, LIGHTNING_FIRE_RESISTANCE_TICKS, 1));
        int cooldown = target.invulnerableTime;
        target.invulnerableTime = 0;
        Vec3 motion = target.getDeltaMovement();
        boolean marked = target.hurtMarked;
        DamageSource source = new DamageSource(ECDamageTypes.holder(level, DamageTypes.LIGHTNING_BOLT), null, player);
        if (target.hurt(source, LIGHTNING_DAMAGE)) {
            // 带攻击者的伤害原版会再击退一次：速度和标记原样放回，只留近战那一下的击退。
            // 标记不能硬设 true：玩家目标的近战击退包 Player.attack 已经发过、标记已清、服务端速度也复位了，设 true 会把挨打前的速度再发一遍，抹掉近战击退
            target.setDeltaMovement(motion);
            target.hurtMarked = marked;
            target.igniteForSeconds(LIGHTNING_FIRE_SECONDS);
        } else {
            // 被拦下：受伤冷却放回去，别让这次清零白白给后面的攻击开了口子
            target.invulnerableTime = Math.max(target.invulnerableTime, cooldown);
        }
        return true;
    }

    // 比现在晚一个间隔以上的当成别的存档留下的（单人换了个世界，时间比原来的早），不算数
    private static boolean lightningReady(UUID player, long now) {
        if (LIGHTNING_READY.size() > 256) {
            Iterator<Map.Entry<UUID, Long>> it = LIGHTNING_READY.entrySet().iterator();
            while (it.hasNext()) {
                long ready = it.next().getValue();
                if (ready <= now || ready - now > LIGHTNING_COOLDOWN) {
                    it.remove();
                }
            }
        }
        Long ready = LIGHTNING_READY.get(player);
        return ready == null || ready <= now || ready - now > LIGHTNING_COOLDOWN;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_DURATION;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BLOCK;
    }

    @Override
    public boolean canPerformAction(ItemStack stack, ItemAbility toolAction) {
        return ItemAbilities.DEFAULT_SWORD_ACTIONS.contains(toolAction) || ItemAbilities.DEFAULT_SHIELD_ACTIONS.contains(toolAction);
    }

    // 两端都举，客户端才有格挡姿势；MRU 不够照样能格挡
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            ForgedSwordData.read(stack).ifPresent(data -> applySecondary(stack, data.secondary(), player));
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    public static boolean applySecondary(ItemStack stack, Element secondary, Player player) {
        double multiplier = stack.getItem() instanceof ForgedElementalSwordItem sword ? sword.primaryDurationMultiplier(stack) : 1D;
        switch (secondary) {
            case FIRE -> {
                if (!MRUDrain.playerUseMRU(player, stack, COST)) {
                    return false;
                }
                player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, selfTicks(USE_FIRE_RESISTANCE_TICKS, multiplier), 0));
                int seconds = Math.max(1, Math.round(selfTicks(USE_IGNITE_SECONDS * 20, multiplier) / 20F));
                for (LivingEntity entity : player.level().getEntitiesOfClass(LivingEntity.class, igniteArea(player),
                        entity -> ignites(entity, player))) {
                    entity.igniteForSeconds(seconds);
                }
                return true;
            }
            case WATER -> {
                // 身上已有生命恢复（不管是谁给的、几级）就不刷新、不扣
                if (player.hasEffect(MobEffects.REGENERATION) || !MRUDrain.playerUseMRU(player, stack, COST)) {
                    return false;
                }
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, selfTicks(USE_REGENERATION_TICKS, multiplier), 0));
                return true;
            }
            case EARTH -> {
                if (!MRUDrain.playerUseMRU(player, stack, COST)) {
                    return false;
                }
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, selfTicks(USE_RESISTANCE_TICKS, multiplier), 0));
                return true;
            }
            case AIR -> {
                if (!MRUDrain.playerUseMRU(player, stack, COST)) {
                    return false;
                }
                int ticks = selfTicks(USE_AIR_TICKS, multiplier);
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ticks, 0));
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, ticks, 0));
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    public static AABB igniteArea(Player player) {
        return new AABB(player.getX() - 2D, player.getY() - 1D, player.getZ() - 2D, player.getX() + 2D, player.getY() + 3D, player.getZ() + 2D);
    }

    public static boolean ignites(LivingEntity entity, Player player) {
        return entity != player && entity.isAlive() && entity instanceof Enemy && !(entity instanceof Player)
                && !entity.isSpectator() && !ECEntityRules.isSpared(entity) && !entity.isAlliedTo(player);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        MRUStaffItem.mruTooltip(stack, tooltip);
        if (appendForgedLines(stack, tooltip).isEmpty()) {
            return;
        }
        tooltip.add(MRUStaffItem.usage("tooltip.essentialcraft5.forged_elemental_sword.block"));
        AttunementFamily family = AttunementFamily.of(stack);
        if (Attunement.isMaxed(stack) && family != null && family.active()) {
            // 同调总开关关掉、这个家族被关掉时升格配方不认中心（AttunementAscensionRecipe.acceptsCenter），这一行也不写；
            // 升格配方的阶戳要求按「升到下一阶」算（同 AttunementAscensionRecipe.requiredRank）
            int rank = AttunementConfig.requiredRank(Attunement.stage(stack) + 1);
            tooltip.add((rank > 0 ? Component.translatable("tooltip.essentialcraft5.forged_elemental_sword.promotable_rank", rank)
                    : Component.translatable("tooltip.essentialcraft5.forged_elemental_sword.promotable")).withStyle(ChatFormatting.GOLD));
        }
    }

    // 裁决之刃也用这一段
    protected Optional<ForgedSwordData> appendForgedLines(ItemStack stack, List<Component> tooltip) {
        Optional<ForgedSwordData> forged = ForgedSwordData.read(stack);
        if (forged.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.forged_elemental_sword.unforged").withStyle(ChatFormatting.GRAY));
            return forged;
        }
        ForgedSwordData data = forged.get();
        tooltip.add(Component.translatable("tooltip.essentialcraft5.forged_elemental_sword.primary", elementName(data.primary()))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.essentialcraft5.forged_elemental_sword.secondary", elementName(data.secondary()))
                .withStyle(ChatFormatting.GRAY));
        int emberDamage = emberBonus(data);
        if (emberDamage > 0) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.forged_elemental_sword.ember_damage", emberDamage).withStyle(ChatFormatting.GRAY));
        }
        double durations = primaryDurationMultiplier(stack);
        if (data.primary() != Element.COMBINED) {
            tooltip.add(MRUStaffItem.usage("tooltip.essentialcraft5.forged_elemental_sword.hit_primary", COST,
                    Component.translatable("tooltip.essentialcraft5.forged_elemental_sword.hit." + data.primary().id(),
                            AttunementStageLines.seconds(primaryTicks(data.primary(), durations)))));
        }
        Set<EmberEffect> effects = data.effects();
        List<Component> onTarget = new ArrayList<>();
        List<Component> onSelf = new ArrayList<>();
        for (EmberEffect effect : effects) {
            (effect.self() ? onSelf : onTarget).add(Component.translatable(effect.translationKey()));
        }
        int emberCost = emberCost(stack);
        if (!onTarget.isEmpty()) {
            tooltip.add(MRUStaffItem.usage("tooltip.essentialcraft5.forged_elemental_sword.hit_target", emberCost,
                    AttunementStageLines.seconds(emberTicks(stack)), join(onTarget)));
        }
        if (!onSelf.isEmpty()) {
            tooltip.add(MRUStaffItem.usage(onTarget.isEmpty() ? "tooltip.essentialcraft5.forged_elemental_sword.hit_self"
                    : "tooltip.essentialcraft5.forged_elemental_sword.hit_self_same_cost", emberCost, join(onSelf)));
        }
        if (data.secondary() != Element.COMBINED) {
            tooltip.add(MRUStaffItem.usage("tooltip.essentialcraft5.forged_elemental_sword.use", COST,
                    Component.translatable("tooltip.essentialcraft5.forged_elemental_sword.use." + data.secondary().id(),
                            AttunementStageLines.seconds(useTicks(data.secondary(), durations)))));
        }
        return forged;
    }

    private static MutableComponent elementName(Element element) {
        ChatFormatting color = switch (element) {
            case FIRE -> ChatFormatting.RED;
            case WATER -> ChatFormatting.AQUA;
            case EARTH -> ChatFormatting.GREEN;
            case AIR -> ChatFormatting.YELLOW;
            case COMBINED -> ChatFormatting.LIGHT_PURPLE;
        };
        return Component.translatable(element.translationKey()).withStyle(color);
    }

    private static Component join(List<Component> parts) {
        MutableComponent out = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                out.append(Component.translatable("tooltip.essentialcraft5.forged_elemental_sword.separator"));
            }
            out.append(parts.get(i));
        }
        return out;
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
