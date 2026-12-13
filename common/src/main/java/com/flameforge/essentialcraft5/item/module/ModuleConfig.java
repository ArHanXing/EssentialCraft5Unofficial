package com.flameforge.essentialcraft5.item.module;

import com.flameforge.essentialcraft5.config.ECConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

// disabled 里的模块新的装不上（装上只会白占一格），已经装着的照常能拆，不能把格子锁死；slots 改小以后已装的照留，超出格数的不生效、能拆。
// 各模块自己的小节用 section 登记在这一节里面；GameTest 用 setTestOverrides，不碰真配置。
public final class ModuleConfig {

    // 也是终端包、配方的上限
    public static final int MAX_SLOTS = 4;

    public record Values(Set<ResourceLocation> disabled, int slotsHelmet, int slotsChest, int slotsLegs, int slotsBoots, boolean requireFullSet) {

        public Values {
            disabled = Set.copyOf(disabled);
        }

        public int slots(ArmorItem.Type type) {
            return switch (type) {
                case HELMET -> slotsHelmet;
                case CHESTPLATE -> slotsChest;
                case LEGGINGS -> slotsLegs;
                case BOOTS -> slotsBoots;
                case BODY -> 0;
            };
        }

        public boolean isDisabled(ResourceLocation id) {
            return disabled.contains(id);
        }
    }

    public static final Values DEFAULTS = new Values(Set.of(), 2, 2, 1, 1, true);

    private static final List<Consumer<ModConfigSpec.Builder>> SECTIONS = new ArrayList<>();

    @Nullable
    private static ModConfigSpec.ConfigValue<List<? extends String>> disabled;
    @Nullable
    private static ModConfigSpec.IntValue slotsHelmet;
    @Nullable
    private static ModConfigSpec.IntValue slotsChest;
    @Nullable
    private static ModConfigSpec.IntValue slotsLegs;
    @Nullable
    private static ModConfigSpec.IntValue slotsBoots;
    @Nullable
    private static ModConfigSpec.BooleanValue requireFullSet;
    @Nullable
    private static volatile Values testOverride;
    // 配置事件可能在别的线程发，只动这个计数，ModuleCache 的旧快照随之作废
    private static volatile int generation;

    @Nullable
    private static List<? extends String> cachedList;
    private static Set<ResourceLocation> cachedSet = Set.of();

    private ModuleConfig() {
    }

    // 必须在 ECConfig 建规格之前调（模块注册类的 init() 里）；consumer 里自己 push / pop
    public static void section(Consumer<ModConfigSpec.Builder> consumer) {
        SECTIONS.add(consumer);
    }

    public static void define(ModConfigSpec.Builder builder) {
        builder.comment("Modules for the Computer Guy's Suit (terminal chapter).", "宅男套装的模块（终端与模块一章）").push("computer_modules");
        disabled = builder.comment(
                        "Module ids listed here cannot be installed, and have no effect and cost no MRU while already installed; they can still be removed.",
                        "e.g. [\"essentialcraft5:rewind_module\"] on PvP servers.",
                        "列在这里的模块（注册名）装不上；已经装着的不生效、不耗电，照常能拆。PvP 服可以关回溯，例 [\"essentialcraft5:rewind_module\"]")
                .defineListAllowEmpty("disabled", List.of(), o -> o instanceof String s && ResourceLocation.tryParse(s) != null);
        slotsHelmet = builder.comment("Module slots of the helmet.", "头盔的模块槽")
                .defineInRange("slots_helmet", DEFAULTS.slotsHelmet(), 0, MAX_SLOTS);
        slotsChest = builder.comment("Module slots of the chestplate.", "胸甲的模块槽")
                .defineInRange("slots_chestplate", DEFAULTS.slotsChest(), 0, MAX_SLOTS);
        slotsLegs = builder.comment("Module slots of the leggings.", "护腿的模块槽")
                .defineInRange("slots_leggings", DEFAULTS.slotsLegs(), 0, MAX_SLOTS);
        slotsBoots = builder.comment("Module slots of the boots.", "靴子的模块槽")
                .defineInRange("slots_boots", DEFAULTS.slotsBoots(), 0, MAX_SLOTS);
        requireFullSet = builder.comment(
                        "Whether modules only work while all four pieces of the suit are worn (otherwise each worn piece's modules work on their own).",
                        "是否要穿齐四件模块才生效（关掉时穿着哪件，哪件上的模块就生效）")
                .define("require_full_set", DEFAULTS.requireFullSet());
        for (Consumer<ModConfigSpec.Builder> section : SECTIONS) {
            section.accept(builder);
        }
        builder.pop();
    }

    public static Values values() {
        Values override = testOverride;
        if (override != null) {
            return override;
        }
        if (slotsHelmet == null) {
            return DEFAULTS;
        }
        return new Values(disabledIds(), ECConfig.get(slotsHelmet), ECConfig.get(slotsChest), ECConfig.get(slotsLegs), ECConfig.get(slotsBoots),
                ECConfig.get(requireFullSet));
    }

    public static boolean isDisabled(ResourceLocation id) {
        return values().isDisabled(id);
    }

    static int generation() {
        return generation;
    }

    static void bump() {
        generation++;
    }

    private static synchronized Set<ResourceLocation> disabledIds() {
        if (disabled == null) {
            return Set.of();
        }
        List<? extends String> list;
        try {
            list = disabled.get();
        } catch (IllegalStateException e) {
            list = disabled.getDefault();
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

    // 同一段同步代码里设、测、置回
    public static void setTestOverrides(@Nullable Values values) {
        testOverride = values;
        generation++;
    }
}
