package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.api.IMRUResistanceItem;
import com.flameforge.essentialcraft5.api.MRUResistance;
import com.flameforge.essentialcraft5.api.MRUVision;
import com.flameforge.essentialcraft5.item.armor.ArmorBonus;
import com.flameforge.essentialcraft5.item.armor.ArmorLook;
import com.flameforge.essentialcraft5.item.armor.ConfiguredArmorStats;
import com.flameforge.essentialcraft5.item.armor.ECArmorItem;
import com.flameforge.essentialcraft5.item.armor.IMRUShieldArmor;
import com.flameforge.essentialcraft5.item.armor.MRUShield;
import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.item.attunement.AttunementStageLines;
import com.flameforge.essentialcraft5.item.module.ArmorModules;
import com.flameforge.essentialcraft5.item.module.IModularArmor;
import com.flameforge.essentialcraft5.item.module.ModuleConfig;
import com.flameforge.essentialcraft5.item.module.ModuleType;
import com.flameforge.essentialcraft5.mru.MRUItemStorage;
import com.flameforge.essentialcraft5.registry.ECComputer;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

// 原作属性是 0、防护全靠 ISpecialArmor 吸收；这里护甲是真的原版属性，盔甲条、保护附魔、穿甲照常算。
// 有电才挡，每件只挡自己那一份，扣不起这件就不挡；原作任意一件有电就按四件合计吸收，扣不起电照样吸收，剩 1 MRU 就永远免疫。
// 原作数组里护腿份额比胸甲高，照魔力防护把胸、腿换过来。不是储存物品，免得被别的东西当电池抽。
// 穿在玩家身上不掉耐久（扣电代替耐久），别的生物照常掉；四件的 MRU 抗性穿齐对腐化和辐射全免。
public class ComputerArmorItem extends ECArmorItem implements IMRUShieldArmor, IMRUResistanceItem, CreativeVariants, IModularArmor,
        AttunementStageLines {

    // 原作没覆盖盔甲模型；贴图 128×64，是原版布局的两倍分辨率
    public static final ArmorLook LOOK = ArmorLook.vanilla("special/armor/computer_layer_1", "special/armor/computer_layer_2");
    public static final String STATS_KEY = "computer_armor";

    private final ConfiguredArmorStats stats;

    public ComputerArmorItem(Type type, Properties properties, ArmorBonus bonus) {
        super(ECComputer.MATERIAL, type, properties, LOOK, bonus);
        this.stats = new ConfiguredArmorStats(type, STATS_KEY, true, bonus);
    }

    public static int share(Type type) {
        return switch (type) {
            case HELMET, BOOTS -> 3;
            case CHESTPLATE -> 8;
            case LEGGINGS -> 6;
        };
    }

    @Override
    public boolean shields(ItemStack stack, DamageSource source) {
        return ECComputer.Config.values().shieldScope().covers(source);
    }

    @Override
    public int shieldShare(Type type) {
        return share(type);
    }

    @Override
    public int mruPerDamage(ItemStack stack) {
        return ECComputer.Config.values().mruPerDamage();
    }

    // 0 阶和原来一样，只是攻击者是别的玩家时最多挡一半、单价 ×2
    @Override
    public @Nullable Coverage coverage(ItemStack stack, DamageSource source) {
        return ComputerAttunement.coverage(stack, getType(), source);
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        if (slot != getEquipmentSlot()) {
            return super.getDefaultAttributeModifiers(slot);
        }
        ECComputer.Config.Values values = ECComputer.Config.values();
        Type type = getType();
        // 生命、移速配成 0 也照样放修饰符（数额 0），热改成 0 后脱装不留残余，见 ConfiguredArmorStats；没有移速的部位放 0
        return stats.modifiers(new ConfiguredArmorStats.Piece(values.armor(type), values.toughness(), values.knockbackResistance(),
                values.maxHealth(type), values.movementSpeed(type)));
    }

    public static UUID healthModifierId(Type type) {
        return ConfiguredArmorStats.healthModifierId(type, STATS_KEY);
    }

    public static UUID speedModifierId(Type type) {
        return ConfiguredArmorStats.speedModifierId(type, STATS_KEY);
    }

    @Override
    public <T extends LivingEntity> int damageItem(ItemStack stack, int amount, T entity, Consumer<T> onBroken) {
        return entity instanceof Player ? 0 : amount;
    }

    // 原版修理配方的产物是新建的一件，两件上装着的模块、存的 MRU、非诅咒附魔全没了；砂轮合并时下面那件的模块也被吞掉。
    // 穿在玩家身上本来就不掉耐久，不修没有损失；铁砧照原版，右边那件会被当材料吃掉。
    @Override
    public boolean isRepairable(ItemStack stack) {
        return false;
    }

    @Override
    public @Nullable ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new MRUItemStorage(stack, ECComputer.Config.values().maxMru(), false);
    }

    @Override
    public float getResistance(ItemStack stack, MRUResistance.Type type) {
        return 1F;
    }

    @Override
    public List<ItemStack> creativeVariants() {
        return MRUStaffItem.variants(this);
    }

    @Override
    public int moduleSlots(ItemStack stack) {
        Type type = getType();
        return ModuleConfig.values().slots(type) + ComputerAttunement.slotBonus(type, Attunement.stage(stack));
    }

    @Override
    @Nullable
    public Component attunementStageLine(ItemStack stack, int stage) {
        return ComputerAttunement.stageLine(stage);
    }

    public static String descriptionKey(Type type) {
        return "tooltip.essentialcraft5.computer_" + type.getName();
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        ECComputer.Config.Values values = ECComputer.Config.values();
        Type type = getType();
        if (type == Type.HELMET) {
            tooltip.add(Component.translatable(descriptionKey(type), Component.keybind(ComputerArmorEvents.KEY_NIGHT_VISION))
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        } else {
            tooltip.add(Component.translatable(descriptionKey(type)).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
        int stage = Attunement.stage(stack);
        ECComputer.Config.Attuned attuned = ECComputer.Config.attuned();
        int price = attuned.price(values.mruPerDamage(), stage);
        tooltip.add(Component.translatable("tooltip.essentialcraft5.computer_armor.shield." + values.shieldScope().name().toLowerCase(Locale.ROOT),
                price).withStyle(ChatFormatting.DARK_PURPLE));
        if (stage >= ComputerAttunement.MAGIC_STAGE) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.computer_armor.shield.magic",
                    Math.round(price * attuned.magicPriceMultiplier())).withStyle(ChatFormatting.DARK_PURPLE));
        }
        if (stage >= ComputerAttunement.PIERCING_STAGE) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.computer_armor.shield.piercing",
                    Math.round(attuned.piercingShare() * 100D) + "%", Math.round(price * attuned.piercingPriceMultiplier())).withStyle(ChatFormatting.DARK_PURPLE));
        }
        MRUStaffItem.mruTooltip(stack, tooltip);
        moduleTooltip(stack, tooltip);
        tooltip.add(Component.translatable("tooltip.essentialcraft5.computer_armor.fullset").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.essentialcraft5.computer_armor.fullset.thorns", Math.round(values.thornsRatio() * 100D) + "%")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("tooltip.essentialcraft5.computer_armor.fullset.boost", Component.keybind(ComputerArmorEvents.KEY_BOOST))
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        if (MRUVision.grantsVision(stack)) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.mru_vision.worn").withStyle(ChatFormatting.DARK_AQUA));
        }
    }

    private void moduleTooltip(ItemStack stack, List<Component> tooltip) {
        int slots = ArmorModules.slots(stack);
        List<ArmorModules.Installed> installed = ArmorModules.installed(stack);
        if (slots <= 0 && installed.isEmpty()) {
            return;
        }
        tooltip.add(Component.translatable("tooltip.essentialcraft5.module.slots", installed.size(), slots).withStyle(ChatFormatting.DARK_PURPLE));
        for (ArmorModules.Installed module : installed) {
            ModuleType type = module.type();
            Component name = type != null ? type.displayName() : Component.literal(module.id().toString());
            tooltip.add(Component.translatable(module.on() ? "tooltip.essentialcraft5.module.line" : "tooltip.essentialcraft5.module.line.off", name)
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
