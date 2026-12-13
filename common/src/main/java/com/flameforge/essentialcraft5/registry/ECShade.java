package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.MobMaterialItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredItem;

// 暗影核心、恶魔之誓先注册成普通材料：八 / 九阶数据 matrix_ranks/rank_8.json、rank_9.json 带 neoforge:item_exists 引用暗影核心，
// 天灾信标的配方、手册、流程工具都按注册名取。
// 暗影核心是富集仓坍缩第三分支（暗影地点 + 外壳里 ≥ 4 个影晶）的产物；恶魔之誓在契约之誉 70「挚契」时潜行拿影晶右键恶魔立誓得到。
// 坍缩分支的数值放 machines.enrichment_chamber.shade.*，不在 general.shade 这一节。
public final class ECShade {

    public static final DeferredItem<MobMaterialItem> SHADE_CORE = ECItems.register("shade_core",
            () -> new MobMaterialItem(new Item.Properties().rarity(Rarity.RARE), "shade_core"), ItemSpec.generated("item/shade_core"));

    public static final DeferredItem<MobMaterialItem> DEMON_OATH = ECItems.register("demon_oath",
            () -> new MobMaterialItem(new Item.Properties().stacksTo(16).rarity(Rarity.EPIC), "demon_oath"), ItemSpec.generated("item/demon_oath"));

    private ECShade() {
    }

    public static void init() {
        ECConfig.general(Config::define);
    }

    public static final class Config {

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("shade");
            builder.pop();
        }
    }
}
