package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.worldgen.hoanna.feature.AttachedClusterFeature;
import com.flameforge.essentialcraft5.worldgen.hoanna.feature.DeadTreeFeature;
import com.flameforge.essentialcraft5.worldgen.hoanna.feature.DebrisPileFeature;
import com.flameforge.essentialcraft5.worldgen.hoanna.feature.LeyVentFeature;
import com.flameforge.essentialcraft5.worldgen.hoanna.feature.MarrowSpikeFeature;
import com.flameforge.essentialcraft5.worldgen.hoanna.feature.MidscapeFeature;
import com.flameforge.essentialcraft5.worldgen.hoanna.feature.MilestoneFeature;
import com.flameforge.essentialcraft5.worldgen.hoanna.feature.OutcropFeature;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.SimpleBlockConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.List;

// 名字是地物类型的注册名（minecraft:worldgen/feature），和 placed feature 不是一个注册表。
// configured / placed feature 和各群系每一步的列表是 tools/gen/hoanna_features.py 生成的数据（跑 hoanna_biomes.py），
// 这里只放 placed feature 的键，给测试和展示厅按键取。
// 地物参数是数据，数据包可覆盖，没有服务端配置；新地物只挂海纳尔群系，主世界不变。
public final class ECHoannaFeatures {

    public static final DeferredHolder<Feature<?>, LeyVentFeature> LEY_VENT_FEATURE =
            ECRegistries.FEATURES.register("ley_vent_patch", () -> new LeyVentFeature(NoneFeatureConfiguration.CODEC));
    public static final DeferredHolder<Feature<?>, MarrowSpikeFeature> MARROW_SPIKE_FEATURE =
            ECRegistries.FEATURES.register("marrow_spike", () -> new MarrowSpikeFeature(NoneFeatureConfiguration.CODEC));
    public static final DeferredHolder<Feature<?>, DebrisPileFeature> DEBRIS_PILE_FEATURE =
            ECRegistries.FEATURES.register("debris_pile", () -> new DebrisPileFeature(DebrisPileFeature.Config.CODEC));
    public static final DeferredHolder<Feature<?>, DeadTreeFeature> DEAD_TREE_FEATURE =
            ECRegistries.FEATURES.register("dead_tree", () -> new DeadTreeFeature(NoneFeatureConfiguration.CODEC));
    public static final DeferredHolder<Feature<?>, OutcropFeature> OUTCROP_FEATURE =
            ECRegistries.FEATURES.register("outcrop", () -> new OutcropFeature(NoneFeatureConfiguration.CODEC));
    public static final DeferredHolder<Feature<?>, AttachedClusterFeature> ATTACHED_CLUSTER_FEATURE =
            ECRegistries.FEATURES.register("attached_cluster", () -> new AttachedClusterFeature(SimpleBlockConfiguration.CODEC));
    public static final DeferredHolder<Feature<?>, MidscapeFeature> MIDSCAPE_FEATURE =
            ECRegistries.FEATURES.register("midscape", () -> new MidscapeFeature(NoneFeatureConfiguration.CODEC));
    public static final DeferredHolder<Feature<?>, MilestoneFeature> MILESTONE_FEATURE =
            ECRegistries.FEATURES.register("milestone", () -> new MilestoneFeature(NoneFeatureConfiguration.CODEC));

    public static final ResourceKey<PlacedFeature> HOANNA_LEY_VENT = placed("hoanna_ley_vent");
    public static final ResourceKey<PlacedFeature> HOANNA_LEY_VENT_SPARSE = placed("hoanna_ley_vent_sparse");
    public static final ResourceKey<PlacedFeature> HOANNA_CRIMSON_GROWTH = placed("hoanna_crimson_growth");
    public static final ResourceKey<PlacedFeature> FROST_MARROW_SPIKES = placed("frost_marrow_spikes");
    public static final ResourceKey<PlacedFeature> FROZEN_DEBRIS = placed("frozen_debris");
    public static final ResourceKey<PlacedFeature> TIDE_BUD_BED = placed("tide_bud_bed");
    public static final ResourceKey<PlacedFeature> RADIANT_CLUSTER_HOTSPOT = placed("radiant_cluster_hotspot");
    public static final ResourceKey<PlacedFeature> SCORCHED_GROUND = placed("scorched_ground");
    public static final ResourceKey<PlacedFeature> DEAD_TREE = placed("dead_tree");
    public static final ResourceKey<PlacedFeature> BONE_PILE = placed("bone_pile");
    public static final ResourceKey<PlacedFeature> TITANITE_OUTCROP = placed("titanite_outcrop");
    public static final ResourceKey<PlacedFeature> UMBRAL_CLUSTER_PATCH = placed("umbral_cluster_patch");
    public static final ResourceKey<PlacedFeature> OBSIDIAN_STUB = placed("obsidian_stub");
    public static final ResourceKey<PlacedFeature> ABYSSAL_SALT_DISK = placed("abyssal_salt_disk");
    public static final ResourceKey<PlacedFeature> SUNKEN_DEBRIS = placed("sunken_debris");
    public static final ResourceKey<PlacedFeature> RUIN_DEBRIS = placed("ruin_debris");
    public static final ResourceKey<PlacedFeature> HOANNA_MIDSCAPE = placed("hoanna_midscape");
    public static final ResourceKey<PlacedFeature> HOANNA_MILESTONE = placed("hoanna_milestone");

    // 测试按它核对这些地物只出现在海纳尔
    public static final List<ResourceKey<PlacedFeature>> ALL_PLACED = List.of(HOANNA_LEY_VENT, HOANNA_LEY_VENT_SPARSE, HOANNA_CRIMSON_GROWTH,
            FROST_MARROW_SPIKES, FROZEN_DEBRIS, TIDE_BUD_BED, RADIANT_CLUSTER_HOTSPOT, SCORCHED_GROUND, DEAD_TREE, BONE_PILE, TITANITE_OUTCROP,
            UMBRAL_CLUSTER_PATCH, OBSIDIAN_STUB, ABYSSAL_SALT_DISK, SUNKEN_DEBRIS, RUIN_DEBRIS, HOANNA_MIDSCAPE, HOANNA_MILESTONE);

    private ECHoannaFeatures() {
    }

    private static ResourceKey<PlacedFeature> placed(String name) {
        return ResourceKey.create(Registries.PLACED_FEATURE, EssentialCraft5.id(name));
    }

    public static void init() {
    }
}
