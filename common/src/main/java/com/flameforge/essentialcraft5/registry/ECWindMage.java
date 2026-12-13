package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.entity.MRUArrowEntity;
import com.flameforge.essentialcraft5.entity.WindMageEntity;
import com.flameforge.essentialcraft5.item.WindMageArmorItem;
import com.flameforge.essentialcraft5.item.armor.ECArmorItem;
import com.flameforge.essentialcraft5.player.WindPact;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

// 新旧名：实体 entitywindmage → wind_mage、entitymruarrow → mru_arrow；entityEgg:3 → wind_mage_spawn_egg（只在创造栏）。
// helm / chest / legs / boots_wind → wind_mage_hood / robe / leggings / boots：改名免得和注风的 wind_helmet 等混淆。
// 掉落表 windmage_apprentice / normal / archmage → wind_mage_apprentice / wind_mage / wind_mage_archmage。
// 主世界刷怪表 wind_mage_spawns.json 照原作权重 2、每群 1~6；海纳尔另有一份，不要改这份。风之契约的三项也在这里登记。
public final class ECWindMage {

    // 追踪 64 格照原作；同步间隔用原版怪物的 3，原作是 1
    public static final DeferredHolder<EntityType<?>, EntityType<WindMageEntity>> WIND_MAGE = ECEntities.register("wind_mage",
            EntityType.Builder.<WindMageEntity>of(WindMageEntity::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.8F).clientTrackingRange(4).updateInterval(3));

    // 追踪 64 格照原作；同步间隔用原版箭的 20，客户端自己模拟弹道
    public static final DeferredHolder<EntityType<?>, EntityType<MRUArrowEntity>> MRU_ARROW = ECEntities.register("mru_arrow",
            EntityType.Builder.<MRUArrowEntity>of(MRUArrowEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(4).updateInterval(20));

    public static final int SPAWN_EGG_BACKGROUND = 0x101D31;
    public static final int SPAWN_EGG_HIGHLIGHT = 0x64CBCB;
    public static final DeferredItem<ECEntities.SpawnEgg> WIND_MAGE_SPAWN_EGG =
            ECEntities.spawnEgg("wind_mage_spawn_egg", WIND_MAGE, SPAWN_EGG_BACKGROUND, SPAWN_EGG_HIGHLIGHT);

    public static final DeferredItem<WindMageArmorItem> WIND_MAGE_HOOD = armor("wind_mage_hood", ArmorItem.Type.HELMET, 128, ItemTags.HEAD_ARMOR);
    public static final DeferredItem<WindMageArmorItem> WIND_MAGE_ROBE = armor("wind_mage_robe", ArmorItem.Type.CHESTPLATE, 384, ItemTags.CHEST_ARMOR);
    public static final DeferredItem<WindMageArmorItem> WIND_MAGE_LEGGINGS = armor("wind_mage_leggings", ArmorItem.Type.LEGGINGS, 256, ItemTags.LEG_ARMOR);
    public static final DeferredItem<WindMageArmorItem> WIND_MAGE_BOOTS = armor("wind_mage_boots", ArmorItem.Type.BOOTS, 128, ItemTags.FOOT_ARMOR);

    private ECWindMage() {
    }

    public static void init() {
        ECEntities.attributes(WIND_MAGE, WindMageEntity::createAttributes);
        ECEntities.spawnPlacement(WIND_MAGE, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                WindMageEntity.SPAWN_RULES);
        ECConfig.general(WindMageEntity.Config::define);
        // 风之契约的三项写在 general.wind 里，排在 ECWind 那几项后面
        ECConfig.general(WindPact.Config::define);
    }

    // 粒子贴图借魔力板：盔甲贴图不在图集里
    private static DeferredItem<WindMageArmorItem> armor(String name, ArmorItem.Type type, int durability, TagKey<Item> forgeTag) {
        return ECItems.register(name, () -> new WindMageArmorItem(type, new Item.Properties().durability(durability)),
                ECArmorItem.icon3d("item/misc/magicplate").tags(forgeTag));
    }
}
