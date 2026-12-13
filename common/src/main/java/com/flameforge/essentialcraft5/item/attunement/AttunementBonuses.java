package com.flameforge.essentialcraft5.item.attunement;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.ForgedElementalSwordItem;
import com.google.common.collect.MapMaker;
import com.google.common.collect.Multimap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.ItemAttributeModifierEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.function.ToDoubleBiFunction;

// 刀剑每阶的攻击直接并进物品本体那一条，提示框还是一行；这一份不进增伤池，总闸改管「属性栏 × 池子」的乘积，打首领、打玩家的上限不变。
// 用哪个 UUID 只看物品种类，数额为 0 的也照放，原版脱装时按 UUID 去掉才不留残余；家族被关掉时照给，不收回已给的东西。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class AttunementBonuses {

    private static final UUID[] HEALTH_IDS = ids(0x01);
    private static final UUID[] MOVE_IDS = ids(0x11);
    private static final UUID[] ATTACK_SPEED_IDS = ids(0x21);
    private static final UUID[] ARMOR_IDS = ids(0x31);
    private static final UUID[] TOUGHNESS_IDS = ids(0x41);
    private static final UUID[] KNOCKBACK_IDS = ids(0x51);
    private static final UUID BLADE_ATTACK_ID = UUID.fromString("5b1f3a0e-2c7d-4a61-9d1e-7a3c0e5f1b61");
    // 修饰符按 UUID 判等，不能用 WeakHashMap，要按对象身份的弱键表；原版换装时挂到玩家身上的就是事件里造出来的这个对象
    private static final Map<AttributeModifier, Double> BLADE_SHARE = new MapMaker().weakKeys().makeMap();

    record Bonus(Supplier<Attribute> attribute, AttributeModifier.Operation operation, UUID[] ownIds, String name,
                 ToDoubleBiFunction<ItemStack, Integer> amount) {
    }

    static final List<Bonus> ARMOR_BONUSES = List.of(
            new Bonus(() -> Attributes.MAX_HEALTH, AttributeModifier.Operation.ADDITION, HEALTH_IDS, "Attunement health",
                    (stack, stage) -> armorFamily(stack) == null ? 0D : ArmorBaseStats.healthPerStage(armorFamily(stack)) * stage),
            new Bonus(() -> Attributes.ARMOR, AttributeModifier.Operation.ADDITION, ARMOR_IDS, "Attunement armor",
                    (stack, stage) -> armorFamily(stack) == null ? 0D
                            : ArmorBaseStats.armor(armorFamily(stack), AttunementFamily.slotOf(stack, AttunementFamily.Kind.ARMOR), stage)),
            new Bonus(() -> Attributes.ARMOR_TOUGHNESS, AttributeModifier.Operation.ADDITION, TOUGHNESS_IDS, "Attunement armor toughness",
                    (stack, stage) -> armorFamily(stack) == null ? 0D : ArmorBaseStats.toughness(armorFamily(stack), stage)),
            new Bonus(() -> Attributes.KNOCKBACK_RESISTANCE, AttributeModifier.Operation.ADDITION, KNOCKBACK_IDS, "Attunement knockback resistance",
                    (stack, stage) -> armorFamily(stack) == null ? 0D : ArmorBaseStats.knockback(armorFamily(stack), stage)),
            // 移速、攻速词条每件给四分之一（MULTIPLY_BASE 相加，四件合计 = 词条表里的数），见 ArmorGrowth
            new Bonus(() -> Attributes.MOVEMENT_SPEED, AttributeModifier.Operation.MULTIPLY_BASE, MOVE_IDS, "Attunement movement speed",
                    (stack, stage) -> ArmorGrowth.pieceSpeed(stack, GearStat.MOVE_SPEED)),
            new Bonus(() -> Attributes.ATTACK_SPEED, AttributeModifier.Operation.MULTIPLY_BASE, ATTACK_SPEED_IDS, "Attunement attack speed",
                    (stack, stage) -> ArmorGrowth.pieceSpeed(stack, GearStat.ATTACK_SPEED)));

    private AttunementBonuses() {
    }

    private static UUID[] ids(int first) {
        UUID[] out = new UUID[4];
        for (int i = 0; i < 4; i++) {
            out[i] = UUID.fromString(String.format("5b1f3a0e-2c7d-4a61-9d1e-7a3c0e5f1b%02x", first + i));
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
        EquipmentSlot slot = event.getSlotType();
        if (AttunementFamily.slotOf(stack, family.kind()) != slot) {
            return;
        }
        if (family.kind() == AttunementFamily.Kind.ARMOR) {
            if (slot.getType() != EquipmentSlot.Type.ARMOR) {
                return;
            }
            int index = slot.getIndex() & 3;
            for (Bonus bonus : ARMOR_BONUSES) {
                grant(event, bonus.attribute().get(), bonus.operation(), bonus.ownIds()[index], bonus.name(), bonus.amount().applyAsDouble(stack, stage), null);
            }
        } else if (family.line() == AttunementFamily.Line.BLADE && slot == EquipmentSlot.MAINHAND) {
            double base = ownAttack(event.getOriginalModifiers().get(Attributes.ATTACK_DAMAGE));
            double bonus = bladeAttackBonus(family, stage, base);
            AttributeModifier merged = grant(event, Attributes.ATTACK_DAMAGE, AttributeModifier.Operation.ADDITION, BLADE_ATTACK_ID, "Attunement attack damage",
                    bonus, ForgedElementalSwordItem.ATTACK_MODIFIER_ID);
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
        return ownAttack(stack.getItem().getAttributeModifiers(EquipmentSlot.MAINHAND, stack).get(Attributes.ATTACK_DAMAGE));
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
        for (UUID id : new UUID[]{ForgedElementalSwordItem.ATTACK_MODIFIER_ID, BLADE_ATTACK_ID}) {
            AttributeModifier modifier = attack.getModifier(id);
            Double share = modifier == null ? null : BLADE_SHARE.get(modifier);
            if (share == null || !(share > 0D)) {
                continue;
            }
            double rest = 1D + modifier.getAmount() - share;
            if (rest > 0D) {
                g = Math.max(g, (1D + modifier.getAmount()) / rest);
            }
        }
        return g;
    }

    private static double ownAttack(Collection<AttributeModifier> modifiers) {
        AttributeModifier own = null;
        for (AttributeModifier modifier : modifiers) {
            if (modifier.getOperation() != AttributeModifier.Operation.ADDITION) {
                continue;
            }
            if (modifier.getId().equals(ForgedElementalSwordItem.ATTACK_MODIFIER_ID)) {
                return modifier.getAmount();
            }
            if (own == null) {
                own = modifier;
            }
        }
        return own == null ? 0D : own.getAmount();
    }

    @Nullable
    static AttributeModifier grant(ItemAttributeModifierEvent event, Attribute attribute, AttributeModifier.Operation operation, UUID ownId, String name, double amount,
                      @Nullable UUID preferred) {
        if (!(amount > 0D)) {
            return null;
        }
        AttributeModifier base = mergeTarget(event, attribute, operation, preferred);
        if (base == null) {
            AttributeModifier added = new AttributeModifier(ownId, name, amount, operation);
            event.addModifier(attribute, added);
            return added;
        }
        // 修饰符按 UUID 判等：先去掉旧的再加回同一个 UUID 的合计。
        // 事件改过的表是按哈希排的，提示框里的行序会和 0 阶时不同（比如攻速跑到攻击伤害上面），1 阶起各阶一致，没法从这个事件里控制
        event.removeModifier(attribute, base);
        AttributeModifier merged = new AttributeModifier(base.getId(), base.getName(), base.getAmount() + amount, operation);
        event.addModifier(attribute, merged);
        return merged;
    }

    // 取它现在在表里的样子：前面的监听器可能已经按同一个 UUID 换过数
    @Nullable
    static AttributeModifier mergeTarget(ItemAttributeModifierEvent event, Attribute attribute, AttributeModifier.Operation operation, @Nullable UUID preferred) {
        AttributeModifier first = null;
        for (AttributeModifier original : event.getOriginalModifiers().get(attribute)) {
            if (original.getOperation() != operation) {
                continue;
            }
            AttributeModifier current = current(event, attribute, operation, original.getId());
            if (current == null) {
                continue;
            }
            if (preferred != null && preferred.equals(original.getId())) {
                return current;
            }
            if (first == null) {
                first = current;
            }
        }
        return first;
    }

    @Nullable
    private static AttributeModifier current(ItemAttributeModifierEvent event, Attribute attribute, AttributeModifier.Operation operation, UUID id) {
        Multimap<Attribute, AttributeModifier> modifiers = event.getModifiers();
        for (AttributeModifier current : modifiers.get(attribute)) {
            if (current.getId().equals(id) && current.getOperation() == operation) {
                return current;
            }
        }
        return null;
    }

    // 原版只在物品变了时才换修饰符，改配置不改物品，不重挂的话要脱了再穿才生效。
    // 重载事件可能在文件监视线程上发，回主线程做。
    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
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
            Multimap<Attribute, AttributeModifier> modifiers = stack.getAttributeModifiers(slot);
            player.getAttributes().removeAttributeModifiers(modifiers);
            player.getAttributes().addTransientAttributeModifiers(modifiers);
        }
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }
}
