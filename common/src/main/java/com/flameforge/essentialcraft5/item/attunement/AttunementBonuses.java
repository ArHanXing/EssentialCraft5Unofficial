package com.flameforge.essentialcraft5.item.attunement;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.data.ECModifierIds;
import com.google.common.collect.MapMaker;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleBiFunction;

// 刀剑每阶的攻击直接并进物品本体那一条，提示框还是一行；这一份不进增伤池，总闸改管「属性栏 × 池子」的乘积，打首领、打玩家的上限不变。
// 用哪个 id 只看物品种类，数额为 0 的也照放，原版脱装时按 id 去掉才不留残余；家族被关掉时照给，不收回已给的东西。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class AttunementBonuses {

    private static final ResourceLocation[] HEALTH_IDS = ids("health");
    private static final ResourceLocation[] MOVE_IDS = ids("move");
    private static final ResourceLocation[] ATTACK_SPEED_IDS = ids("attack_speed");
    private static final ResourceLocation[] ARMOR_IDS = ids("armor");
    private static final ResourceLocation[] TOUGHNESS_IDS = ids("toughness");
    private static final ResourceLocation[] KNOCKBACK_IDS = ids("knockback");
    private static final ResourceLocation BLADE_ATTACK_ID = ECModifierIds.ATTUNEMENT_BLADE_ATTACK;
    private static final ResourceLocation OWN_ATTACK_ID = Item.BASE_ATTACK_DAMAGE_ID;
    // 修饰符按值判等，不能用 WeakHashMap，要按对象身份的弱键表；原版换装时挂到玩家身上的就是事件里造出来的这个对象
    private static final Map<AttributeModifier, Double> BLADE_SHARE = new MapMaker().weakKeys().makeMap();

    record Bonus(Holder<Attribute> attribute, AttributeModifier.Operation operation, ResourceLocation[] ownIds, String name,
                 ToDoubleBiFunction<ItemStack, Integer> amount) {
    }

    static final List<Bonus> ARMOR_BONUSES = List.of(
            new Bonus(Attributes.MAX_HEALTH, AttributeModifier.Operation.ADD_VALUE, HEALTH_IDS, "Attunement health",
                    (stack, stage) -> armorFamily(stack) == null ? 0D : ArmorBaseStats.healthPerStage(armorFamily(stack)) * stage),
            new Bonus(Attributes.ARMOR, AttributeModifier.Operation.ADD_VALUE, ARMOR_IDS, "Attunement armor",
                    (stack, stage) -> armorFamily(stack) == null ? 0D
                            : ArmorBaseStats.armor(armorFamily(stack), AttunementFamily.slotOf(stack, AttunementFamily.Kind.ARMOR), stage)),
            new Bonus(Attributes.ARMOR_TOUGHNESS, AttributeModifier.Operation.ADD_VALUE, TOUGHNESS_IDS, "Attunement armor toughness",
                    (stack, stage) -> armorFamily(stack) == null ? 0D : ArmorBaseStats.toughness(armorFamily(stack), stage)),
            new Bonus(Attributes.KNOCKBACK_RESISTANCE, AttributeModifier.Operation.ADD_VALUE, KNOCKBACK_IDS, "Attunement knockback resistance",
                    (stack, stage) -> armorFamily(stack) == null ? 0D : ArmorBaseStats.knockback(armorFamily(stack), stage)),
            // 移速、攻速词条每件给四分之一（MULTIPLY_BASE 相加，四件合计 = 词条表里的数），见 ArmorGrowth
            new Bonus(Attributes.MOVEMENT_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, MOVE_IDS, "Attunement movement speed",
                    (stack, stage) -> ArmorGrowth.pieceSpeed(stack, GearStat.MOVE_SPEED)),
            new Bonus(Attributes.ATTACK_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, ATTACK_SPEED_IDS, "Attunement attack speed",
                    (stack, stage) -> ArmorGrowth.pieceSpeed(stack, GearStat.ATTACK_SPEED)));

    private AttunementBonuses() {
    }

    private static ResourceLocation[] ids(String kind) {
        ResourceLocation[] out = new ResourceLocation[4];
        for (int i = 0; i < 4; i++) {
            out[i] = ECModifierIds.attunement(kind, i);
        }
        return out;
    }

    @Nullable
    private static AttunementFamily armorFamily(ItemStack stack) {
        AttunementFamily family = AttunementFamily.of(stack);
        return family != null && family.kind() == AttunementFamily.Kind.ARMOR ? family : null;
    }

    @SubscribeEvent
    public static void onAttunementAttributes(ItemAttributeModifierEvent event) {
        ItemStack stack = event.getItemStack();
        int stage = Attunement.stage(stack);
        if (stage <= 0) {
            return;
        }
        AttunementFamily family = AttunementFamily.of(stack);
        if (family == null) {
            return;
        }
        // 属性事件不分槽位、一次给全，加成只放在这件该在的那个槽位
        EquipmentSlot slot = AttunementFamily.slotOf(stack, family.kind());
        if (family.kind() == AttunementFamily.Kind.ARMOR) {
            if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) {
                return;
            }
            int index = slot.getIndex() & 3;
            for (Bonus bonus : ARMOR_BONUSES) {
                grant(event, slot, bonus.attribute(), bonus.operation(), bonus.ownIds()[index], bonus.amount().applyAsDouble(stack, stage), null);
            }
        } else if (family.line() == AttunementFamily.Line.BLADE && slot == EquipmentSlot.MAINHAND) {
            double base = ownAttack(event.getDefaultModifiers().modifiers(), slot);
            double bonus = bladeAttackBonus(family, stage, base);
            AttributeModifier merged = grant(event, slot, Attributes.ATTACK_DAMAGE, AttributeModifier.Operation.ADD_VALUE, BLADE_ATTACK_ID,
                    bonus, OWN_ATTACK_ID);
            if (merged != null) {
                BLADE_SHARE.put(merged, bonus);
            }
        }
    }

    // 1 + base 是提示框原本显示的「N 攻击伤害」；每阶保底 1 点，低攻击的剑升阶也看得出来。
    // 取到 0.5 放在这里，不改物品按整数攻击缓存的属性表。
    public static double bladeAttackBonus(AttunementFamily family, int stage, double base) {
        if (stage <= 0) {
            return 0D;
        }
        double ratio = Math.max(0D, GearGrowthConfig.bladeAttackPerStage(family));
        if (!(ratio > 0D)) {
            return 0D;
        }
        double perStage = Math.max(1D, (1D + Math.max(0D, base)) * ratio);
        return Math.round(perStage * stage * 2D) / 2D;
    }

    public static double bladeAttackBonus(ItemStack stack) {
        AttunementFamily family = AttunementFamily.of(stack);
        if (family == null || family.kind() != AttunementFamily.Kind.WEAPON || family.line() != AttunementFamily.Line.BLADE) {
            return 0D;
        }
        return bladeAttackBonus(family, Attunement.stage(stack), bladeBaseAttack(stack));
    }

    public static double bladeBaseAttack(ItemStack stack) {
        ItemAttributeModifiers own = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        if (own.modifiers().isEmpty()) {
            own = stack.getItem().getDefaultAttributeModifiers(stack);
        }
        return ownAttack(own.modifiers(), EquipmentSlot.MAINHAND);
    }

    // 按物品自己算：身上别的加法攻击（力量药水、饰品）会让真实占比比 g 小，总闸按 g 折算偏保守，可以接受
    public static double bladeAttackFactor(ItemStack stack) {
        double bonus = bladeAttackBonus(stack);
        if (!(bonus > 0D)) {
            return 1D;
        }
        double base = 1D + Math.max(0D, bladeBaseAttack(stack));
        return (base + bonus) / base;
    }

    public static double appliedBladeFactor(Player player) {
        AttributeInstance attack = player.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attack == null) {
            return 1D;
        }
        double g = 1D;
        for (ResourceLocation id : new ResourceLocation[]{OWN_ATTACK_ID, BLADE_ATTACK_ID}) {
            AttributeModifier modifier = attack.getModifier(id);
            Double share = modifier == null ? null : BLADE_SHARE.get(modifier);
            if (share == null || !(share > 0D)) {
                continue;
            }
            double rest = 1D + modifier.amount() - share;
            if (rest > 0D) {
                g = Math.max(g, (1D + modifier.amount()) / rest);
            }
        }
        return g;
    }

    private static double ownAttack(List<ItemAttributeModifiers.Entry> entries, EquipmentSlot slot) {
        AttributeModifier own = null;
        for (ItemAttributeModifiers.Entry entry : entries) {
            AttributeModifier modifier = entry.modifier();
            if (!entry.attribute().is(Attributes.ATTACK_DAMAGE) || !entry.slot().test(slot)
                    || modifier.operation() != AttributeModifier.Operation.ADD_VALUE) {
                continue;
            }
            if (modifier.id().equals(OWN_ATTACK_ID)) {
                return modifier.amount();
            }
            if (own == null) {
                own = modifier;
            }
        }
        return own == null ? 0D : own.amount();
    }

    @Nullable
    static AttributeModifier grant(ItemAttributeModifierEvent event, EquipmentSlot slot, Holder<Attribute> attribute, AttributeModifier.Operation operation,
                                   ResourceLocation ownId, double amount, @Nullable ResourceLocation preferred) {
        if (!(amount > 0D)) {
            return null;
        }
        ItemAttributeModifiers.Entry base = mergeTarget(event, slot, attribute, operation, preferred);
        if (base == null) {
            AttributeModifier added = new AttributeModifier(ownId, amount, operation);
            event.replaceModifier(attribute, added, EquipmentSlotGroup.bySlot(slot));
            return added;
        }
        // 同一属性同一 id 只能有一条：原地换成合计，生效槽位照旧
        AttributeModifier merged = new AttributeModifier(base.modifier().id(), base.modifier().amount() + amount, operation);
        event.replaceModifier(attribute, merged, base.slot());
        return merged;
    }

    // 取它现在在表里的样子：前面的监听器可能已经按同一个 id 换过数
    @Nullable
    static ItemAttributeModifiers.Entry mergeTarget(ItemAttributeModifierEvent event, EquipmentSlot slot, Holder<Attribute> attribute,
                                                    AttributeModifier.Operation operation, @Nullable ResourceLocation preferred) {
        ItemAttributeModifiers.Entry first = null;
        for (ItemAttributeModifiers.Entry original : event.getDefaultModifiers().modifiers()) {
            if (!original.attribute().equals(attribute) || original.modifier().operation() != operation || !original.slot().test(slot)) {
                continue;
            }
            ItemAttributeModifiers.Entry current = current(event, attribute, operation, original.modifier().id());
            if (current == null || !current.slot().test(slot)) {
                continue;
            }
            if (preferred != null && preferred.equals(original.modifier().id())) {
                return current;
            }
            if (first == null) {
                first = current;
            }
        }
        return first;
    }

    @Nullable
    private static ItemAttributeModifiers.Entry current(ItemAttributeModifierEvent event, Holder<Attribute> attribute, AttributeModifier.Operation operation,
                                                        ResourceLocation id) {
        for (ItemAttributeModifiers.Entry current : event.getModifiers()) {
            if (current.attribute().equals(attribute) && current.modifier().id().equals(id) && current.modifier().operation() == operation) {
                return current;
            }
        }
        return null;
    }

    // 原版只在物品变了时才换修饰符，改配置不改物品，不重挂的话要脱了再穿才生效。
    // 重载事件可能在文件监视线程上发，回主线程做。
    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class ConfigRefresh {
        private ConfigRefresh() {
        }

        @SubscribeEvent
        public static void onAttunementBonusConfigReloading(ModConfigEvent.Reloading event) {
            ModConfig config = event.getConfig();
            if (config.getType() != ModConfig.Type.SERVER || !EssentialCraft5.MODID.equals(config.getModId())) {
                return;
            }
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server != null) {
                server.execute(() -> server.getPlayerList().getPlayers().forEach(AttunementBonuses::reapply));
            }
        }
    }

    public static void reapply(ServerPlayer player) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.isEmpty() || Attunement.stage(stack) <= 0 || AttunementFamily.of(stack) == null) {
                continue;
            }
            stack.getAttributeModifiers().forEach(slot, (attribute, modifier) -> {
                AttributeInstance instance = player.getAttribute(attribute);
                if (instance != null) {
                    instance.removeModifier(modifier.id());
                    instance.addTransientModifier(modifier);
                }
            });
        }
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }
}
