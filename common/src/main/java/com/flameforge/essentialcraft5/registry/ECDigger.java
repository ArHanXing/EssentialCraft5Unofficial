package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.item.ElementalTier;
import com.flameforge.essentialcraft5.item.MagicalDiggerItem;
import com.flameforge.essentialcraft5.item.PaleGemItem;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.RegistryObject;

// 淡青宝石不进任何 forge 共享标签：原作把它登记进 gemDiamond / gemEmerald 矿辞，能在任何模组的配方里当钻石，还能自循环、在米斯莱熔炉里换成真钻石。
// 只建 EC 内部标签 DIAMONDS、EMERALDS，只有原作用矿辞 gemDiamond / gemEmerald 的 EC 配方改用它们；淡青宝石自己的配方、熔炉的钻石 ↔ 绿宝石、注风、矿石加工不换。
// 写死原版物品的两处也不收，照原作：水晶成型器的钻石格、往绿宝石块上丢钻石 / 绿宝石的地面仪式。
// 魔力挖掘器范围挖按玩家本人的权限逐格走真破坏事件，推迟到本 tick 末尾。
public final class ECDigger {

    public static final TagKey<Item> DIAMONDS = ECTags.modItem("diamonds");
    public static final TagKey<Item> EMERALDS = ECTags.modItem("emeralds");

    public static final RegistryObject<MagicalDiggerItem> MAGICAL_DIGGER = ECItems.register("magical_digger",
            () -> new MagicalDiggerItem(ElementalTier.ELEMENTAL, 1, -2.8F, new Item.Properties().stacksTo(1)),
            ItemSpec.handheld("item/tools/magicaldigger").tags(ItemTags.PICKAXES, ItemTags.CLUSTER_MAX_HARVESTABLES));

    /** 原作 genitem meta 40（gemPale） */
    public static final RegistryObject<PaleGemItem> PALE_GEM = ECItems.register("pale_gem",
            () -> new PaleGemItem(new Item.Properties()),
            ItemSpec.generated("item/misc/gempale"));

    private ECDigger() {
    }

    public static void init() {
        ElementalTier.init();
    }
}
