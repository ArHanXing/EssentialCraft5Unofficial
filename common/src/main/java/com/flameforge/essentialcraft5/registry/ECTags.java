package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

// 只在数据文件里用、代码不查的标签写在 tools/tags 下的 JSON，由 datagen 生成，不进这里
// 矿辞到标签的对照见 tools/oredict_map.json
public final class ECTags {

    public static final TagKey<Item> CURIOS_RING = item("curios", "ring");
    public static final TagKey<Item> CURIOS_NECKLACE = item("curios", "necklace");
    public static final TagKey<Item> CURIOS_BELT = item("curios", "belt");

    // 框架在 tools/tags/framework.json 建空标签，成员由物品所在的模块往里加
    public static final TagKey<Item> MRU_VISION = modItem("mru_vision");

    // 目前没有方块要求它，留给以后的方块和数据包用
    public static final TagKey<Block> NEEDS_WIND_TOOL = modBlock("needs_wind_tool");

    // 矩阵图谱、同调度、击杀台账都不认这些实体；还没注册的实体在 growth_excluded.json 里写成 required: false
    public static final TagKey<EntityType<?>> GROWTH_EXCLUDED = modEntity("growth_excluded");
    public static final TagKey<EntityType<?>> CODEX_END = modEntity("codex_end");
    public static final TagKey<EntityType<?>> CODEX_EXPEDITION = modEntity("codex_expedition");
    public static final TagKey<EntityType<?>> CODEX_NETHER = modEntity("codex_nether");
    public static final TagKey<EntityType<?>> HOANNA_NATIVES = modEntity("hoanna_natives");
    // 没有攻击者的自伤本来就不算，这个标签用来另外排除
    public static final TagKey<DamageType> UNSHIELDABLE = TagKey.create(Registries.DAMAGE_TYPE, EssentialCraft5.id("unshieldable"));
    // 每件带着各不相同的 NBT，两件叠不到一格（已填充地图、玩家头颅、成书）；交易界面只有一个投放格，要价超过 1 件就永远交不上
    // 所以要价夹到 1 件、不进贵价池；整合包往交易池加同类物品时往这里加
    public static final TagKey<Item> DEMON_UNSTACKABLE = modItem("demon_unstackable");
    public static final TagKey<Item> MATRIX_ATTUNED = modItem("matrix_attuned");
    public static final TagKey<Block> CONDENSE_CASING = modBlock("condense_casing");

    // 这几套的 isRepairable 一律为假：原版修理配方新建一件只留诅咒附魔，砂轮合并只留上面那件，同调阶、同调度、阶戳、MRU 都会丢；
    // 修理配方只问网格里第一件，按有没有同调数据判断挡不全。魔力修复器原地修、不动 NBT，按这个标签放行。
    // 宅男盔甲不在里面：穿在身上不掉耐久，修复器本来就不修它。
    public static final TagKey<Item> MRU_REPAIRABLE = modItem("mru_repairable");

    private ECTags() {
    }

    public static TagKey<Item> item(String namespace, String path) {
        return ItemTags.create(ResourceLocation.fromNamespaceAndPath(namespace, path));
    }

    public static TagKey<Item> modItem(String path) {
        return ItemTags.create(EssentialCraft5.id(path));
    }

    public static TagKey<Block> block(String namespace, String path) {
        return BlockTags.create(ResourceLocation.fromNamespaceAndPath(namespace, path));
    }

    public static TagKey<Block> modBlock(String path) {
        return BlockTags.create(EssentialCraft5.id(path));
    }

    public static TagKey<EntityType<?>> modEntity(String path) {
        return TagKey.create(Registries.ENTITY_TYPE, EssentialCraft5.id(path));
    }

    public static TagKey<Item> attunementFamily(String family) {
        return modItem("attunement/" + family);
    }
}
