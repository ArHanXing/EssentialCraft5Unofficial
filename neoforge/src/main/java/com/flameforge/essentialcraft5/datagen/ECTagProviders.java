package com.flameforge.essentialcraft5.datagen;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECBlocks;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesB;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesC;
import com.flameforge.essentialcraft5.registry.ECItems;
import com.flameforge.essentialcraft5.registry.ECSunkenDistrict;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.EntityTypeTagsProvider;
import net.minecraft.data.tags.ItemTagsProvider;
import net.minecraft.data.tags.TagsProvider;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

// 标签两个来源：注册时 BlockSpec / ItemSpec 声明的，和 tools/tags 下每个模块一个的 json（"blocks"、"items" 两节，标签 → 成员列表）。
// 成员写注册名或 "#标签"；本模组的成员必须存在，写错 datagen 报错，别的命名空间的按可选处理。
// 原作矿辞到标签的对照见 tools/oredict_map.json。
public final class ECTagProviders {

    private ECTagProviders() {
    }

    public static class Blocks extends BlockTagsProvider {

        public Blocks(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup, ExistingFileHelper files) {
            super(output, lookup, EssentialCraft5.MODID, files);
        }

        @Override
        protected void addTags(HolderLookup.Provider provider) {
            for (ECBlocks.Entry entry : ECBlocks.entries()) {
                for (TagKey<Block> tag : entry.spec().blockTagList()) {
                    tag(tag).add(ResourceKey.create(Registries.BLOCK, entry.block().getId()));
                }
            }
            fromFiles("blocks", Registries.BLOCK, this::tag);
        }
    }

    public static class Items extends ItemTagsProvider {

        public Items(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup,
                     CompletableFuture<TagLookup<Block>> blockTags, ExistingFileHelper files) {
            super(output, lookup, blockTags, EssentialCraft5.MODID, files);
        }

        @Override
        protected void addTags(HolderLookup.Provider provider) {
            for (ECItems.Entry entry : ECItems.entries()) {
                for (TagKey<Item> tag : entry.spec().tagList()) {
                    tag(tag).add(ResourceKey.create(Registries.ITEM, entry.item().getId()));
                }
            }
            for (ECBlocks.Entry entry : ECBlocks.entries()) {
                for (TagKey<Item> tag : entry.spec().itemTagList()) {
                    tag(tag).add(ResourceKey.create(Registries.ITEM, entry.block().getId()));
                }
            }
            fromFiles("items", Registries.ITEM, this::tag);
        }
    }

    public static class EntityTypes extends EntityTypeTagsProvider {

        public EntityTypes(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup, ExistingFileHelper files) {
            super(output, lookup, EssentialCraft5.MODID, files);
        }

        @Override
        protected void addTags(HolderLookup.Provider provider) {
            // 1.20.1 这两个是 MobType.WATER，穿刺附魔的加伤现在只认 aquatic 标签
            tag(EntityTypeTags.AQUATIC).add(ECSunkenDistrict.ABYSS_TYRANT.getKey(), ECHoannaNativesB.ABYSSAL_EEL.getKey());
            tag(EntityTypeTags.CAN_BREATHE_UNDER_WATER).add(ECSunkenDistrict.ABYSS_TYRANT.getKey(), ECHoannaNativesB.ABYSSAL_EEL.getKey());
            // 原来的 MobType.UNDEAD：亡灵杀手、治疗与伤害药水反转、水下不溺、凋灵不打都看这个标签
            tag(EntityTypeTags.UNDEAD).add(ECHoannaNativesC.CATACOMB_REVENANT.getKey());
        }
    }

    private static <T> void fromFiles(String section, ResourceKey<? extends Registry<T>> registry,
                                      Function<TagKey<T>, TagsProvider.TagAppender<T>> appender) {
        Path dir = DataFiles.tools().resolve("tags");
        for (Path file : DataFiles.jsonFiles(dir)) {
            JsonObject root = DataFiles.read(file).getAsJsonObject();
            if (!root.has(section)) {
                continue;
            }
            for (Map.Entry<String, JsonElement> tagEntry : root.getAsJsonObject(section).entrySet()) {
                TagKey<T> tag = TagKey.create(registry, ResourceLocation.parse(tagEntry.getKey()));
                TagsProvider.TagAppender<T> tagAppender = appender.apply(tag);
                for (JsonElement member : tagEntry.getValue().getAsJsonArray()) {
                    String value = member.getAsString();
                    if (value.startsWith("#")) {
                        tagAppender.addTag(TagKey.create(registry, ResourceLocation.parse(value.substring(1))));
                    } else {
                        ResourceLocation id = ResourceLocation.parse(value);
                        if (id.getNamespace().equals(EssentialCraft5.MODID) || id.getNamespace().equals("minecraft")) {
                            tagAppender.add(ResourceKey.create(registry, id));
                        } else {
                            tagAppender.addOptional(id);
                        }
                    }
                }
            }
        }
    }
}
