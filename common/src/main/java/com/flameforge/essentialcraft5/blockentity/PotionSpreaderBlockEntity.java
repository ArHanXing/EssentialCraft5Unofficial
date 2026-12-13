package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.ambience.MachineAmbience;
import com.flameforge.essentialcraft5.ambience.MachineAmbiences;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.data.VanillaStackData;
import com.flameforge.essentialcraft5.menu.PotionSpreaderMenu;
import com.flameforge.essentialcraft5.mru.ECCorruption;
import com.flameforge.essentialcraft5.registry.ECDevices;
import com.flameforge.essentialcraft5.util.ECEntityRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// 有害效果只给敌对生物（见 mayReceiveHarmful），有益效果照旧给范围里所有生物；多效果药水的效果全用上，每种各算 mru_usage。
// 瞬间伤害和 forbidden_effects 里的（默认凋零）放不进来，否则就是 17³ 的全自动杀怪器。
// 瞬间治疗不作用于亡灵；对别的生物照原作，只给少血至少一次治疗量的。
// 原作每 tick 查一次 17³ 的实体、每加一次效果发 100 个粒子包；这里按忙闲隔几 tick 查，每个生物一个粒子包。
public class PotionSpreaderBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ModConfigSpec.IntValue maxMRU;
        public static ModConfigSpec.IntValue mruUsage;
        public static ModConfigSpec.IntValue maxSpreadAmount;
        public static ModConfigSpec.BooleanValue generatesCorruption;
        public static ModConfigSpec.IntValue maxCorruptionGen;
        public static ModConfigSpec.ConfigValue<List<? extends String>> forbiddenEffects;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("potion_spreader");
            maxMRU = builder.defineInRange("max_mru", ECConfig.DEVICE_MAX_MRU, 1, Integer.MAX_VALUE);
            mruUsage = builder.comment("MRU used each time one effect is given to one creature.",
                            "每给一个生物加上一种效果消耗的 MRU")
                    .defineInRange("mru_usage", 250, 0, 1_000_000);
            maxSpreadAmount = builder.comment("How many times one potion can be spread.",
                            "一瓶药水能扩散几次")
                    .defineInRange("max_spread_amount", 16, 1, 10000);
            generatesCorruption = builder.comment("Whether the spreader leaks MRU into nearby MRUCUs while working.",
                            "工作时是否向周围泄漏 MRU")
                    .define("generate_corruption", false);
            maxCorruptionGen = builder.comment("Max MRU leaked each time an effect is given (a random amount from 0 to this).",
                            "每加上一次效果最多泄漏多少 MRU（在 0 到这个值之间随机）")
                    .defineInRange("max_corruption_gen", 5, 0, 10000);
            forbiddenEffects = builder.comment(
                            "Potions with any of these effects cannot be put into the spreader.",
                            "Instant harmful effects (Instant Damage) are always forbidden.",
                            "含有这些效果的药水不能放进扩散器。瞬间且有害的效果（瞬间伤害）无论如何都不能放")
                    .defineListAllowEmpty("forbidden_effects", List.of("minecraft:wither"),
                            o -> o instanceof String s && ResourceLocation.tryParse(s) != null);
            builder.pop();
        }

        private static List<? extends String> cachedList;
        private static Set<ResourceLocation> cachedSet = Set.of();

        static synchronized Set<ResourceLocation> forbiddenIds() {
            if (forbiddenEffects == null) {
                return Set.of();
            }
            List<? extends String> list;
            try {
                list = forbiddenEffects.get();
            } catch (IllegalStateException e) {
                list = forbiddenEffects.getDefault();
            }
            if (list != cachedList) {
                Set<ResourceLocation> set = new HashSet<>();
                for (String s : list) {
                    ResourceLocation id = ResourceLocation.tryParse(s);
                    if (id != null) {
                        set.add(id);
                    }
                }
                cachedList = list;
                cachedSet = Set.copyOf(set);
            }
            return cachedSet;
        }
    }

    public static final int SLOT_GEM = 0;
    public static final int FIRST_POTION = 1;
    public static final int POTION_SLOTS = 8;
    public static final int SLOTS = FIRST_POTION + POTION_SLOTS;

    /** 作用范围：以机器为中心各方向 8 格（原作 AABB pos-8 ~ pos+9） */
    public static final int RANGE = 8;
    public static final int BUSY_INTERVAL = 10;
    public static final int IDLE_INTERVAL = 20;

    private static final String TAG_EFFECTS = "loaded_effects";
    private static final String TAG_USES = "uses_left";
    private static final String TAG_MAX_USES = "max_uses";
    private static final String TAG_COLOR = "potion_color";
    public static final int NO_COLOR = -1;

    private final List<MobEffectInstance> loaded = new ArrayList<>();
    private int usesLeft;
    private int maxUses;
    private int cooldown;
    private boolean inventoryDirty = true;
    /** 服务端：装着的药水颜色；客户端：收到的颜色（冒粒子用）。没装时为 {@link #NO_COLOR} */
    private int color = NO_COLOR;

    public PotionSpreaderBlockEntity(BlockPos pos, BlockState state) {
        super(ECDevices.POTION_SPREADER_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), SLOTS);
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        if (slot == SLOT_GEM) {
            return defaultSlotRule(slot, stack);
        }
        return isSpreadable(stack);
    }

    public static boolean isSpreadable(ItemStack stack) {
        if (!(stack.getItem() instanceof PotionItem)) {
            return false;
        }
        List<MobEffectInstance> effects = VanillaStackData.effects(stack);
        if (effects.isEmpty()) {
            return false;
        }
        for (MobEffectInstance effect : effects) {
            if (isForbidden(effect.getEffect())) {
                return false;
            }
        }
        return true;
    }

    public static boolean isForbidden(Holder<MobEffect> effect) {
        return isForbidden(effect.value());
    }

    public static boolean isForbidden(MobEffect effect) {
        if (effect.isInstantenous() && effect.getCategory() == MobEffectCategory.HARMFUL) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.MOB_EFFECT.getKey(effect);
        return id != null && Config.forbiddenIds().contains(id);
    }

    public static boolean shouldApply(LivingEntity target, MobEffectInstance effect) {
        Holder<MobEffect> holder = effect.getEffect();
        MobEffect type = holder.value();
        if (isForbidden(type)) {
            return false;
        }
        if (type.getCategory() == MobEffectCategory.HARMFUL && !mayReceiveHarmful(target)) {
            return false;
        }
        if (type.isInstantenous()) {
            if (holder.is(MobEffects.HEAL)) {
                if (target.isInvertedHealAndHarm()) {
                    return false;
                }
                float heal = Math.max(4 << effect.getAmplifier(), 0);
                return target.getHealth() + heal <= target.getMaxHealth();
            }
            if (holder.is(MobEffects.SATURATION)) {
                // 饱和只对玩家有用，吃饱了也不浪费
                return target instanceof Player player && player.getFoodData().needsFood();
            }
            // 别的模组的瞬间效果没法判断「已经有了」，照原作每次都加
            return true;
        }
        return !target.hasEffect(holder) && target.canBeAffected(effect);
    }

    // 只给敌对生物，而且不是 isSpared 的（起了名字、拴着绳）：17³ 的范围会伸进邻居的领地，
    // 效果又不走伤害事件，领地保护和 PvP 开关都管不到。
    public static boolean mayReceiveHarmful(LivingEntity target) {
        return target instanceof Enemy && !ECEntityRules.isSpared(target);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    // 物品栏每次变动都会走到这里，借这个时机下一 tick 就看有没有新药水可装
    @Override
    public void setChanged() {
        inventoryDirty = true;
        super.setChanged();
    }

    @Override
    protected void serverTick() {
        if (!(level instanceof ServerLevel serverLevel) || neighborPowered()) {
            return;
        }
        if (loaded.isEmpty()) {
            if (inventoryDirty || --cooldown <= 0) {
                inventoryDirty = false;
                cooldown = IDLE_INTERVAL;
                loadNextPotion();
            }
            if (loaded.isEmpty()) {
                return;
            }
            cooldown = 0;
        }
        if (--cooldown > 0) {
            return;
        }
        boolean applied = spread(serverLevel);
        cooldown = applied ? BUSY_INTERVAL : IDLE_INTERVAL;
        if (applied) {
            usesLeft--;
            if (usesLeft <= 0) {
                unload();
            }
            markSaved();
        }
    }

    private void loadNextPotion() {
        for (int slot = FIRST_POTION; slot < SLOTS; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (!isSpreadable(stack)) {
                continue;
            }
            for (MobEffectInstance effect : VanillaStackData.effects(stack)) {
                loaded.add(new MobEffectInstance(effect));
            }
            maxUses = ECConfig.get(Config.maxSpreadAmount);
            usesLeft = maxUses;
            inventory.extractItem(slot, 1, false);
            colorChanged();
            return;
        }
    }

    private void unload() {
        loaded.clear();
        usesLeft = 0;
        maxUses = 0;
        colorChanged();
    }

    private boolean spread(ServerLevel serverLevel) {
        int usage = ECConfig.get(Config.mruUsage);
        // 一次都加不起就连实体都不用查
        if (mru.getMRU() < usage) {
            return false;
        }
        AABB box = new AABB(worldPosition.getX() - RANGE, worldPosition.getY() - RANGE, worldPosition.getZ() - RANGE,
                worldPosition.getX() + RANGE + 1, worldPosition.getY() + RANGE + 1, worldPosition.getZ() + RANGE + 1);
        List<LivingEntity> targets = serverLevel.getEntitiesOfClass(LivingEntity.class, box,
                entity -> entity.isAlive() && !entity.isSpectator() && entity.isAffectedByPotions());
        if (targets.isEmpty()) {
            return false;
        }
        boolean corruption = ECConfig.get(Config.generatesCorruption);
        boolean appliedAny = false;
        for (LivingEntity target : targets) {
            boolean appliedHere = false;
            boolean outOfMRU = false;
            for (MobEffectInstance effect : loaded) {
                if (mru.getMRU() < usage) {
                    // 加到一半 MRU 用完：不能直接 return，这个生物已经加上的效果照样要计次、发粒子（多效果药水才会遇到）
                    outOfMRU = true;
                    break;
                }
                if (!shouldApply(target, effect)) {
                    continue;
                }
                if (apply(target, effect)) {
                    mru.extractMRU(usage, true);
                    appliedHere = true;
                    if (corruption) {
                        ECCorruption.randomIncreaseAt(serverLevel, worldPosition, serverLevel.random, ECConfig.get(Config.maxCorruptionGen));
                    }
                }
            }
            if (appliedHere) {
                appliedAny = true;
                serverLevel.sendParticles(ParticleTypes.EFFECT, target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ(),
                        12, target.getBbWidth() * 0.5D, target.getBbHeight() * 0.4D, target.getBbWidth() * 0.5D, 0.05D);
            }
            if (outOfMRU) {
                break;
            }
        }
        return appliedAny;
    }

    private static boolean apply(LivingEntity target, MobEffectInstance effect) {
        Holder<MobEffect> holder = effect.getEffect();
        if (holder.value().isInstantenous()) {
            holder.value().applyInstantenousEffect(null, null, target, effect.getAmplifier(), 1D);
            return true;
        }
        return target.addEffect(new MobEffectInstance(holder, effect.getDuration(), effect.getAmplifier(), true,
                effect.isVisible(), effect.showIcon()));
    }

    private void colorChanged() {
        int newColor = loaded.isEmpty() ? NO_COLOR : effectColor(loaded);
        if (newColor != color) {
            color = newColor;
            if (level != null && !level.isClientSide) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        markSaved();
    }

    /** 新版算出来带不透明的 alpha 位，去掉以和旧档、NO_COLOR（-1）区分开 */
    private static int effectColor(List<MobEffectInstance> effects) {
        return PotionContents.getColor(effects) & 0xFFFFFF;
    }

    private void markSaved() {
        if (level != null) {
            level.blockEntityChanged(worldPosition);
        }
    }

    @Override
    protected void clientTick() {
        if (level == null || color == NO_COLOR) {
            return;
        }
        double r = (color >> 16 & 255) / 255D;
        double g = (color >> 8 & 255) / 255D;
        double b = (color & 255) / 255D;
        // 速度照旧传颜色分量，粒子的飘动和 1.20.1 一样
        level.addParticle(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, (float) r, (float) g, (float) b),
                worldPosition.getX() + 0.5D, worldPosition.getY() + 0.5D, worldPosition.getZ() + 0.5D, r, g, b);
    }

    public List<MobEffectInstance> loadedEffects() {
        return List.copyOf(loaded);
    }

    public int usesLeft() {
        return usesLeft;
    }

    public int maxUses() {
        return maxUses;
    }

    public int potionColor() {
        return color;
    }

    @Nullable
    public MobEffectInstance loadedEffect(int i) {
        return i < loaded.size() ? loaded.get(i) : null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        // 空闲时什么都不写（原作这里对空的药水 id 调 toString 会 NPE）
        if (!loaded.isEmpty()) {
            ListTag list = new ListTag();
            for (MobEffectInstance effect : loaded) {
                list.add(effect.save());
            }
            tag.put(TAG_EFFECTS, list);
            tag.putInt(TAG_USES, usesLeft);
            tag.putInt(TAG_MAX_USES, maxUses);
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        loaded.clear();
        usesLeft = 0;
        maxUses = 0;
        ListTag list = tag.getList(TAG_EFFECTS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            // 效果被别的模组删掉了就跳过（load 返回 null）
            MobEffectInstance effect = MobEffectInstance.load(upgradeLegacyEffect(list.getCompound(i)));
            if (effect != null) {
                loaded.add(effect);
            }
        }
        if (!loaded.isEmpty()) {
            usesLeft = tag.getInt(TAG_USES);
            maxUses = Math.max(usesLeft, tag.getInt(TAG_MAX_USES));
            if (usesLeft <= 0) {
                loaded.clear();
                usesLeft = 0;
                maxUses = 0;
            }
        }
        color = tag.contains(TAG_COLOR) ? tag.getInt(TAG_COLOR) : loaded.isEmpty() ? NO_COLOR : effectColor(loaded);
        inventoryDirty = true;
    }

    /**
     * 1.20.1 存的是 {forge:id, Amplifier, Duration, …}，新版只认 {id, amplifier, duration, …}，不改的话旧档里装着的药水全读丢。
     * 原版升级器只管实体和物品上的效果，方块实体里自存的这份得自己改。
     */
    private static CompoundTag upgradeLegacyEffect(CompoundTag old) {
        if (old.contains("id") || !old.contains("forge:id", Tag.TAG_STRING)) {
            return old;
        }
        CompoundTag tag = new CompoundTag();
        tag.putString("id", old.getString("forge:id"));
        tag.putByte("amplifier", old.getByte("Amplifier"));
        tag.putInt("duration", old.getInt("Duration"));
        tag.putBoolean("ambient", old.getBoolean("Ambient"));
        tag.putBoolean("show_particles", !old.contains("ShowParticles") || old.getBoolean("ShowParticles"));
        tag.putBoolean("show_icon", old.contains("ShowIcon") ? old.getBoolean("ShowIcon") : tag.getBoolean("show_particles"));
        if (old.contains("HiddenEffect", Tag.TAG_COMPOUND)) {
            tag.put("hidden_effect", upgradeLegacyEffect(old.getCompound("HiddenEffect")));
        }
        return tag;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putInt(TAG_COLOR, color);
        return tag;
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new PotionSpreaderMenu(id, inventory, this);
    }

    @Override
    protected boolean ambientWorking() {
        return !loaded.isEmpty() && !neighborPowered();
    }

    @Override
    protected MachineAmbience.Profile ambience() {
        return MachineAmbiences.POTION_SPREADER;
    }
}
