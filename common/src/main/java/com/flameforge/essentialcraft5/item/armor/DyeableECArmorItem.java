package com.flameforge.essentialcraft5.item.armor;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.ForgeRegistries;

// 炼药锅洗色要自己登记进 CauldronInteraction.WATER，原版只登记了皮革四件；工作台染色走原版 armor_dye，不用写配方。
// 没染过是白色（原作 getColor 默认 0xFFFFFF，原版皮革是棕色），贴图本身的颜色原样显示。
public class DyeableECArmorItem extends ECArmorItem implements DyeableLeatherItem {

    public static final int DEFAULT_COLOR = 0xFFFFFF;
    public static final ResourceLocation NO_OVERLAY = EssentialCraft5.id("textures/block/null.png");

    public DyeableECArmorItem(ArmorMaterial material, Type type, Properties properties, ArmorLook look) {
        super(material, type, properties, look);
    }

    public DyeableECArmorItem(ArmorMaterial material, Type type, Properties properties, ArmorLook look, ArmorBonus bonus) {
        super(material, type, properties, look, bonus);
    }

    public static int colorOf(ItemStack stack) {
        CompoundTag display = stack.getTagElement(TAG_DISPLAY);
        return display != null && display.contains(TAG_COLOR, Tag.TAG_ANY_NUMERIC) ? display.getInt(TAG_COLOR) : DEFAULT_COLOR;
    }

    @Override
    public int getColor(ItemStack stack) {
        return colorOf(stack);
    }

    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        return "overlay".equals(type) ? NO_OVERLAY.toString() : super.getArmorTexture(stack, entity, slot, type);
    }

    // 原版的表不是线程安全的，放进主线程队列
    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {

        private Setup() {
        }

        @SubscribeEvent
        public static void commonSetup(FMLCommonSetupEvent event) {
            event.enqueueWork(() -> {
                for (Item item : ForgeRegistries.ITEMS.getValues()) {
                    if (item instanceof DyeableECArmorItem) {
                        CauldronInteraction.WATER.put(item, CauldronInteraction.DYED_ITEM);
                    }
                }
            });
        }
    }
}
