package com.flameforge.essentialcraft5.shim.common;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class TierSortingRegistry {
    private static final List<Tier> ORDER = new ArrayList<>(List.of(Tiers.WOOD, Tiers.GOLD, Tiers.STONE,
            Tiers.IRON, Tiers.DIAMOND, Tiers.NETHERITE));
    private static final Map<ResourceLocation, Tier> NAMED = new HashMap<>();

    private TierSortingRegistry() {
    }

    public static synchronized <T extends Tier> T registerTier(T tier, ResourceLocation id, List<?> after, List<?> before) {
        if (NAMED.containsKey(id)) {
            throw new IllegalStateException("重复登记工具等级 " + id);
        }
        int lower = 0;
        int upper = ORDER.size();
        for (Object entry : after) {
            lower = Math.max(lower, ORDER.indexOf(resolve(entry)) + 1);
        }
        for (Object entry : before) {
            int at = ORDER.indexOf(resolve(entry));
            if (at >= 0) {
                upper = Math.min(upper, at);
            }
        }
        if (lower > upper) {
            throw new IllegalArgumentException("工具等级顺序冲突 " + id);
        }
        ORDER.add(lower, tier);
        NAMED.put(id, tier);
        return tier;
    }

    private static Tier resolve(Object entry) {
        return entry instanceof Tier tier ? tier : NAMED.get(entry);
    }

    public static List<Tier> getSortedTiers() {
        return List.copyOf(ORDER);
    }

    public static Tier byName(ResourceLocation id) {
        return NAMED.get(id);
    }

    public static boolean isCorrectTierForDrops(Tier tier, BlockState state) {
        if (state.is(BlockTags.NEEDS_DIAMOND_TOOL)) {
            return tier.getLevel() >= Tiers.DIAMOND.getLevel();
        }
        if (state.is(BlockTags.NEEDS_IRON_TOOL)) {
            return tier.getLevel() >= Tiers.IRON.getLevel();
        }
        return !state.is(BlockTags.NEEDS_STONE_TOOL) || tier.getLevel() >= Tiers.STONE.getLevel();
    }
}
