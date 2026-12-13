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
        return TagKey.create(registry, new ResourceLocation("forge", path));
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
        public static final TagKey<Block> STONE = tag(Registries.BLOCK, "stone");
        public static final TagKey<Block> ORES = tag(Registries.BLOCK, "ores");

        private Blocks() {
        }
    }

    public static final class Items {
        public static final TagKey<Item> STONE = tag(Registries.ITEM, "stone");
        public static final TagKey<Item> ORES = tag(Registries.ITEM, "ores");
        public static final TagKey<Item> GLASS = tag(Registries.ITEM, "glass");
        public static final TagKey<Item> TOOLS = tag(Registries.ITEM, "tools");
        public static final TagKey<Item> SHEARS = tag(Registries.ITEM, "shears");
        public static final TagKey<Item> ARMORS_BOOTS = tag(Registries.ITEM, "armors/boots");
        public static final TagKey<Item> ARMORS_LEGGINGS = tag(Registries.ITEM, "armors/leggings");
        public static final TagKey<Item> ARMORS_HELMETS = tag(Registries.ITEM, "armors/helmets");
        public static final TagKey<Item> ARMORS_CHESTPLATES = tag(Registries.ITEM, "armors/chestplates");
        public static final TagKey<Item> GEMS = tag(Registries.ITEM, "gems");
        public static final TagKey<Item> GEMS_DIAMOND = tag(Registries.ITEM, "gems/diamond");
        public static final TagKey<Item> GEMS_EMERALD = tag(Registries.ITEM, "gems/emerald");

        private Items() {
        }
    }
}
