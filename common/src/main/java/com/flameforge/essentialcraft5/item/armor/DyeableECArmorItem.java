package com.flameforge.essentialcraft5.item.armor;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.data.VanillaStackData;
import net.minecraft.core.Holder;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraft.core.registries.BuiltInRegistries;

// 炼药锅洗色要自己登记进 CauldronInteraction.WATER，原版只登记了皮革四件；工作台染色走原版 armor_dye，物品进 minecraft:dyeable 标签就行，不用写配方。
// 没染过是白色（原作 getColor 默认 0xFFFFFF，原版皮革是棕色），贴图本身的颜色原样显示。
public class DyeableECArmorItem extends ECArmorItem {

    public static final int DEFAULT_COLOR = 0xFFFFFF;
    public static final ResourceLocation NO_OVERLAY = EssentialCraft5.id("textures/block/null.png");

    public DyeableECArmorItem(Holder<ArmorMaterial> material, Type type, Properties properties, ArmorLook look) {
        super(material, type, properties, look);
    }

    public DyeableECArmorItem(Holder<ArmorMaterial> material, Type type, Properties properties, ArmorLook look, ArmorBonus bonus) {
        super(material, type, properties, look, bonus);
    }

    public DyeableECArmorItem(ECArmorMaterial material, Type type, Properties properties, ArmorLook look) {
        super(material, type, properties, look);
    }

    public DyeableECArmorItem(ECArmorMaterial material, Type type, Properties properties, ArmorLook look, ArmorBonus bonus) {
        super(material, type, properties, look, bonus);
    }

    public static int colorOf(ItemStack stack) {
        return VanillaStackData.dyeColor(stack, DEFAULT_COLOR) & 0xFFFFFF;
    }

    public int getColor(ItemStack stack) {
        return colorOf(stack);
    }

    // 原版的表不是线程安全的，放进主线程队列
    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {

        private Setup() {
        }

        @SubscribeEvent
        public static void commonSetup(FMLCommonSetupEvent event) {
            event.enqueueWork(() -> {
                for (Item item : BuiltInRegistries.ITEM) {
                    if (item instanceof DyeableECArmorItem) {
                        CauldronInteraction.WATER.map().put(item, CauldronInteraction.DYED_ITEM);
                    }
                }
            });
        }
    }
}
