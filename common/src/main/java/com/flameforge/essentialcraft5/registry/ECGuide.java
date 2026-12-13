package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.client.guide.GuideScaleConfig;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.ResearchBookItem;
import com.flameforge.essentialcraft5.player.ResearchBookGift;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.RegistryObject;

// 界面、内容、查阅都在客户端 client/guide，自带事件订阅，不用接线。
// 原作按 NBT tier 分 5 个等级，这里只有一本（见 ResearchBookItem）；配方照原作 research_book_0。
// 流程教程的「完成」进度没有 display，不出现在进度界面。
// 送书和手册界面倍数的配置在 init 里登记：general.give_research_book_on_first_join、CLIENT 的 [guide] gui_scale。
public final class ECGuide {

    public static final RegistryObject<ResearchBookItem> RESEARCH_BOOK = ECItems.register("research_book",
            () -> new ResearchBookItem(new Item.Properties().stacksTo(1)),
            ItemSpec.generated("item/book_knowledge"));

    private ECGuide() {
    }

    public static void init() {
        ECConfig.general(ResearchBookGift.Config::define);
        ECConfig.client(GuideScaleConfig::define);
    }
}
