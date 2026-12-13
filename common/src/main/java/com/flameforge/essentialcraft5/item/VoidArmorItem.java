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
import com.flameforge.essentialcraft5.item.attunement.ArmorGrowth;
import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.item.attunement.AttunementStageLines;
import com.flameforge.essentialcraft5.mru.MRUItemStorage;
import com.flameforge.essentialcraft5.registry.ECTags;
import com.flameforge.essentialcraft5.registry.ECVoidArmor;
import com.flameforge.essentialcraft5.util.ECDamageKinds;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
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
import java.util.UUID;
import java.util.function.Consumer;

// 护甲、韧性、击退抗性用原版同部位的修饰符 UUID，别的模组认得出是盔甲本身的数值；原作护甲属性是 0、盔甲条却画 20，这里如实。
// 全套 2 阶的辐射减半乘在末尾，不加进每件的抗性：矩阵五阶、集齐古卷、神秘饰品都在同一个减项里相加，每件加到 0.875 一叠就夹到 0，成了全免。
// 着火持续伤害和细雪冰冻都带 bypasses_armor，3 阶起照旧不挡；耐久得留着：ItemStack.hurtAndBreak 只在物品有耐久时才问 damageItem。
// 护腿原作写着能相位偏移穿过怪物，代码里没有任何实现，不做，也不写这行提示。
public class VoidArmorItem extends ECArmorItem implements IMRUShieldArmor, IMRUResistanceItem, CreativeVariants, AttunementStageLines {

    /** 四件的份额加起来是这么多（原作 damageReduceAmount / 20） */
    public static final int TOTAL_SHARES = MRUShield.TOTAL_SHARES;
    public static final ArmorLook LOOK = ArmorLook.modelArmorEC("special/armor/armorec3void_0", "special/armor/armorec3void_1");
    public static final String STATS_KEY = "void_armor";

    public static final int CAPACITY_STAGE = 1;
    public static final int CAPACITY_MULTIPLIER = 2;
    public static final int RADIATION_STAGE = 2;
    /** 每件的海纳尔辐射抗性：各阶都照原作 0.75 */
    public static final float HOANNA_RADIATION = 0.75F;
    public static final float RADIATION_SET_MULTIPLIER = 0.5F;
    public static final int DISCOUNT_STAGE = 3;
    public static final int ELEMENTAL_STAGE = 3;
    public static final double DISCOUNT = 0.875D;
    public static final double ELEMENTAL_PRICE_MULTIPLIER = 2D;

    private final ConfiguredArmorStats stats;

    public VoidArmorItem(Type type, Properties properties, ArmorBonus bonus) {
        super(ECVoidArmor.MATERIAL, type, properties, LOOK, bonus);
        this.stats = new ConfiguredArmorStats(type, STATS_KEY, false, bonus);
    }

    // 原作数组按 1.12 的槽位下标是靴 3 / 腿 8 / 胸 6 / 头 3（护腿比胸甲高），照魔力防护把胸、腿换过来
    public static int share(Type type) {
        return switch (type) {
            case HELMET, BOOTS -> 3;
            case CHESTPLATE -> 8;
            case LEGGINGS -> 6;
        };
    }

    // 原作 1.12 的 ISpecialArmor 按 (int) max(1, 吸收量) 调 damageArmor，所以每件至少按 1 点算。
    // 极大的伤害夹到 int 上限，扣不起就不挡。
    public static int blockCost(float damage, Type type) {
        return MRUShield.cost(damage, share(type), ECVoidArmor.Config.shield().mruPerDamage());
    }

    public static int capacity(ItemStack stack) {
        long base = ECVoidArmor.Config.shield().maxMru();
        long capacity = Attunement.stage(stack) >= CAPACITY_STAGE ? base * CAPACITY_MULTIPLIER : base;
        return (int) Math.min(Integer.MAX_VALUE, capacity);
    }

    public static double priceMultiplier(int stage) {
        return (stage >= DISCOUNT_STAGE ? DISCOUNT : 1D) * (1D - ArmorGrowth.voidShieldDiscount(stage));
    }

    public static int price(ItemStack stack) {
        return roundPrice(priceMultiplier(Attunement.stage(stack)));
    }

    // 只取整一次，和 MRUShield.cost 实际扣费的算式一样；先把物理单价取整再翻倍的话，单价配成奇数时会比实扣多 1
    public static int elementalPrice(ItemStack stack) {
        return roundPrice(priceMultiplier(Attunement.stage(stack)) * ELEMENTAL_PRICE_MULTIPLIER);
    }

    private static int roundPrice(double multiplier) {
        long price = Math.round(ECVoidArmor.Config.shield().mruPerDamage() * multiplier);
        return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, price));
    }

    @Override
    public boolean shields(ItemStack stack, DamageSource source) {
        return ECDamageKinds.isPhysical(source);
    }

    @Override
    public int shieldShare(Type type) {
        return share(type);
    }

    @Override
    public int mruPerDamage(ItemStack stack) {
        return ECVoidArmor.Config.shield().mruPerDamage();
    }

    // 都不算新覆盖面，照原来的规矩：不要求攻击者，无尽 MRU 晶体照付
    @Override
    public @Nullable Coverage coverage(ItemStack stack, DamageSource source) {
        int stage = Attunement.stage(stack);
        double price = priceMultiplier(stage);
        int share = share(getType());
        if (source.is(DamageTypeTags.BYPASSES_ARMOR)) {
            // 3 阶起无视护甲的也分走一部分：新覆盖面（MRUShield 只给有攻击者、不是玩家的，扣电不认无尽晶体）；
            // 魔法照旧不挡（带 bypasses_armor 的魔法伤害不少，不排除的话等于 3 阶起偷偷挡魔法）
            double piercing = ArmorGrowth.voidPiercingShare();
            if (stage >= ArmorGrowth.voidPiercingStage() && piercing > 0D && !ECDamageKinds.isMagic(source)) {
                return new Coverage(share * piercing, price * ArmorGrowth.voidPiercingPrice(), true);
            }
            return null;
        }
        Coverage coverage = null;
        if (ECDamageKinds.isPhysical(source)) {
            coverage = new Coverage(share, price, false);
        } else if (stage >= ELEMENTAL_STAGE && ECDamageKinds.isElemental(source) && !ECDamageKinds.isMagic(source)) {
            coverage = new Coverage(share, price * ELEMENTAL_PRICE_MULTIPLIER, false);
        }
        // 攻击者是别的玩家：四件合计最多挡 pvp_shield_max_share、单价 × pvp_shield_cost_multiplier（同宅男套装）
        return coverage != null && otherPlayer(source.getEntity(), stack, getType())
                ? coverage.scaled(ArmorGrowth.voidPvpShare(), ArmorGrowth.voidPvpPrice()) : coverage;
    }

    // 自己点的 TNT、自己射的箭照原样挡
    private static boolean otherPlayer(@Nullable Entity attacker, ItemStack stack, Type type) {
        return attacker instanceof Player player && player.getItemBySlot(type.getSlot()) != stack;
    }

    @Override
    public @Nullable Component attunementStageLine(ItemStack stack, int stage) {
        String key = "tooltip.essentialcraft5.attunement.void_armor.stage_" + stage;
        String dodge = AttunementStageLines.percent(VoidArmorEvents.dodgeChance(stage));
        return switch (stage) {
            case 1 -> Component.translatable(key, dodge, AttunementStageLines.percent(ArmorGrowth.voidShieldDiscount(stage)));
            case 2 -> Component.translatable(key, dodge);
            case 3 -> Component.translatable(key, dodge, roundPrice(priceMultiplier(stage)),
                    AttunementStageLines.percent(ArmorGrowth.voidPiercingShare()), AttunementStageLines.number(ArmorGrowth.voidPiercingPrice()));
            case 4 -> Component.translatable(key, dodge);
            default -> null;
        };
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        if (slot != getEquipmentSlot()) {
            return super.getDefaultAttributeModifiers(slot);
        }
        ECVoidArmor.Config.Values values = ECVoidArmor.Config.values();
        // 击退抗性、生命配成 0 也照样放修饰符（数额 0），热改成 0 后脱装不留残余，见 ConfiguredArmorStats
        return stats.modifiers(ConfiguredArmorStats.Piece.of(values.armor(getType()), values.toughness(), values.knockbackResistance(),
                values.maxHealth()));
    }

    // 四件各一个才能叠加；换装时原版按 UUID 去掉旧的
    public static UUID healthModifierId(Type type) {
        return ConfiguredArmorStats.healthModifierId(type, STATS_KEY);
    }

    /** 穿在玩家身上不掉耐久（原作只扣 MRU）；别的生物照常掉 */
    @Override
    public <T extends LivingEntity> int damageItem(ItemStack stack, int amount, T entity, Consumer<T> onBroken) {
        return entity instanceof Player ? 0 : amount;
    }

    /** 不可修理：工作台修理配方、砂轮合并两件会丢掉同调和存着的 MRU；魔力修复器照样修（{@link ECTags#MRU_REPAIRABLE}） */
    @Override
    public boolean isRepairable(ItemStack stack) {
        return false;
    }

    // 固定不是储存物品，免得被当成电池给别的东西付钱
    @Override
    public @Nullable ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new Storage(stack);
    }

    @Override
    public float getResistance(ItemStack stack, MRUResistance.Type type) {
        return switch (type) {
            case MRU_CORRUPTION -> 1F;
            case CORRUPTION_RADIATION -> 0.5F;
            case HOANNA_RADIATION -> HOANNA_RADIATION;
        };
    }

    public static float radiationMultiplier(Player player, MRUResistance.Type type) {
        if (type != MRUResistance.Type.HOANNA_RADIATION) {
            return 1F;
        }
        return VoidArmorEvents.fullSetStage(player) >= RADIATION_STAGE ? RADIATION_SET_MULTIPLIER : 1F;
    }

    @Override
    public List<ItemStack> creativeVariants() {
        return MRUStaffItem.variants(this);
    }

    // 能力在物品建出来时就挂上，那时拿不准阶（ItemStack.copy 先建能力、后抄 NBT，工作台升阶的产物就是复制出来的），所以容量每次现读。
    // 配置改小以后多出来的读不到，下次写入时截断。
    static final class Storage extends MRUItemStorage {

        private final ItemStack stack;

        Storage(ItemStack stack) {
            super(stack, Integer.MAX_VALUE, false);
            this.stack = stack;
        }

        @Override
        public int getMaxMRU() {
            return capacity(stack);
        }

        @Override
        public int getMRU() {
            return Math.min(super.getMRU(), getMaxMRU());
        }

        @Override
        public void setMRU(int amount) {
            super.setMRU(Mth.clamp(amount, 0, getMaxMRU()));
        }

        @Override
        public int addMRU(int amount, boolean doAdd) {
            if (amount <= 0) {
                return amount;
            }
            int max = getMaxMRU();
            long total = (long) getMRU() + amount;
            if (total >= max) {
                if (doAdd) {
                    setMRU(max);
                }
                return (int) (total - max);
            }
            if (doAdd) {
                setMRU((int) total);
            }
            return 0;
        }
    }

    // 护腿没有：原作写的「穿过怪物」没有实现
    @Nullable
    public static String descriptionKey(Type type) {
        return switch (type) {
            case HELMET -> "tooltip.essentialcraft5.void_helmet";
            case CHESTPLATE -> "tooltip.essentialcraft5.void_chestplate";
            case LEGGINGS -> null;
            case BOOTS -> "tooltip.essentialcraft5.void_boots";
        };
    }

    static String percent(double value) {
        return Math.round(value * 100D) + "%";
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        Type type = getType();
        int stage = Attunement.stage(stack);
        // 胸甲的闪避率已经写在同调词条里，这里不再重复一行
        String description = type == Type.CHESTPLATE ? null : descriptionKey(type);
        if (description != null) {
            Component line = type == Type.BOOTS
                    ? Component.translatable(description, percent(VoidArmorEvents.fallReduction(stage)))
                    : Component.translatable(description);
            tooltip.add(line.copy().withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
        int price = price(stack);
        tooltip.add(Component.translatable("tooltip.essentialcraft5.void_armor.shield", price).withStyle(ChatFormatting.DARK_PURPLE));
        if (stage >= ELEMENTAL_STAGE) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.void_armor.shield.elemental", elementalPrice(stack))
                    .withStyle(ChatFormatting.DARK_PURPLE));
        }
        MRUStaffItem.mruTooltip(stack, tooltip);
        // 全套那两行写 0 阶的数，升阶后的数写在同一行后半句：全套的阶要看另外三件，这里拿不到玩家。
        // 对玩家的护盾、闪避上限写在手册里，提示框不再单列
        tooltip.add(Component.translatable("tooltip.essentialcraft5.void_armor.fullset.riposte",
                percent(VoidArmorEvents.RIPOSTE_BONUS), VoidArmorEvents.RIPOSTE_WINDOW / 20).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.essentialcraft5.void_armor.fullset.ward", percent(VoidArmorEvents.WARD_BASE))
                .withStyle(ChatFormatting.GRAY));
        if (MRUVision.grantsVision(stack)) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.mru_vision.worn").withStyle(ChatFormatting.DARK_AQUA));
        }
    }
}
