package com.flameforge.essentialcraft5.shim.common;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;

public final class Tags {
    private Tags() {
    }

    private static <T> TagKey<T> tag(ResourceKey<? extends Registry<T>> registry, String path) {
        return TagKey.create(registry, ResourceLocation.fromNamespaceAndPath("c", path));
    }

    public static final class EntityTypes {
        public static final TagKey<EntityType<?>> BOSSES = tag(Registries.ENTITY_TYPE, "bosses");

        private EntityTypes() {
        }
    }

    public static final class Biomes {
        public static final TagKey<Biome> IS_SNOWY = tag(Registries.BIOME, "is_snowy");

        private Biomes() {
        }
    }

    public static final class Blocks {
        public static final TagKey<Block> ORES = tag(Registries.BLOCK, "ores");
        public static final TagKey<Block> STONES = tag(Registries.BLOCK, "stones");

        private Blocks() {
        }
    }

    public static final class Items {
        public static final TagKey<Item> GEMS = tag(Registries.ITEM, "gems");
        public static final TagKey<Item> GEMS_DIAMOND = tag(Registries.ITEM, "gems/diamond");
        public static final TagKey<Item> GEMS_EMERALD = tag(Registries.ITEM, "gems/emerald");
        public static final TagKey<Item> GLASS_BLOCKS = tag(Registries.ITEM, "glass_blocks");
        public static final TagKey<Item> MUSIC_DISCS = tag(Registries.ITEM, "music_discs");
        public static final TagKey<Item> ORES = tag(Registries.ITEM, "ores");
        public static final TagKey<Item> STONES = tag(Registries.ITEM, "stones");
        public static final TagKey<Item> TOOLS = tag(Registries.ITEM, "tools");
        public static final TagKey<Item> TOOLS_SHEAR = tag(Registries.ITEM, "tools/shear");

        private Items() {
        }
    }
}
