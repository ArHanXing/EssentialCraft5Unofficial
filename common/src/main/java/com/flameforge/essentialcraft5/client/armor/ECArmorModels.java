package com.flameforge.essentialcraft5.client.armor;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.render.MHSArmorModel;
import com.flameforge.essentialcraft5.item.armor.ArmorLook;
import com.flameforge.essentialcraft5.item.armor.DyeableECArmorItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

// 风法师套装这类原作 ItemArmorEC 系列只要 ArmorLook.modelArmorEC(贴图…)，客户端什么都不用写；
// 新的模型形状在模块客户端类的 RegisterLayerDefinitions 里注册层、再调 register；穿戴和图标各用一套实例，图标不会被穿戴渲染改过的姿势带歪。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ECArmorModels {

    public record IconLayout(float centerY, float scale) {
    }

    private record Spec(Function<EquipmentSlot, ModelLayerLocation> layers, Map<EquipmentSlot, IconLayout> icons) {
    }

    private record Baked(Map<EquipmentSlot, HumanoidModel<LivingEntity>> worn, Map<EquipmentSlot, HumanoidModel<LivingEntity>> icons) {
    }

    private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private static final Map<ResourceLocation, Spec> SPECS = new ConcurrentHashMap<>();
    /** 只在渲染线程读写（AddLayers 也在渲染线程发） */
    private static final Map<ResourceLocation, Baked> BAKED = new HashMap<>();

    static {
        register(ArmorLook.MODEL_ARMOR_EC, slot -> switch (slot) {
            case LEGS -> MHSArmorModel.LEGS;
            case CHEST -> MHSArmorModel.CHEST;
            default -> MHSArmorModel.HEAD_FEET;
        }, defaultIcons());
    }

    private ECArmorModels() {
    }

    public static Map<EquipmentSlot, IconLayout> defaultIcons() {
        Map<EquipmentSlot, IconLayout> icons = new EnumMap<>(EquipmentSlot.class);
        icons.put(EquipmentSlot.HEAD, new IconLayout(-4F, 1.25F));
        icons.put(EquipmentSlot.CHEST, new IconLayout(6F, 0.8F));
        icons.put(EquipmentSlot.LEGS, new IconLayout(16.5F, 1.1F));
        icons.put(EquipmentSlot.FEET, new IconLayout(22F, 1.35F));
        return icons;
    }

    // 模型层定义要另外在 RegisterLayerDefinitions 里注册
    public static void register(ResourceLocation id, Function<EquipmentSlot, ModelLayerLocation> layers, Map<EquipmentSlot, IconLayout> icons) {
        SPECS.put(id, new Spec(layers, Map.copyOf(icons)));
    }

    @Nullable
    public static HumanoidModel<LivingEntity> worn(ResourceLocation id, EquipmentSlot slot) {
        Baked baked = BAKED.get(id);
        return baked == null ? null : baked.worn().get(slot);
    }

    @Nullable
    static HumanoidModel<LivingEntity> icon(ResourceLocation id, EquipmentSlot slot) {
        Baked baked = BAKED.get(id);
        return baked == null ? null : baked.icons().get(slot);
    }

    @Nullable
    static IconLayout iconLayout(ResourceLocation id, EquipmentSlot slot) {
        Spec spec = SPECS.get(id);
        return spec == null ? null : spec.icons().get(slot);
    }

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        bake(event.getEntityModels());
    }

    private static void bake(EntityModelSet models) {
        BAKED.clear();
        SPECS.forEach((id, spec) -> {
            Map<EquipmentSlot, HumanoidModel<LivingEntity>> worn = new EnumMap<>(EquipmentSlot.class);
            Map<EquipmentSlot, HumanoidModel<LivingEntity>> icons = new EnumMap<>(EquipmentSlot.class);
            for (EquipmentSlot slot : ARMOR_SLOTS) {
                ModelLayerLocation layer = spec.layers().apply(slot);
                if (layer != null) {
                    worn.put(slot, new HumanoidModel<>(models.bakeLayer(layer)));
                    icons.put(slot, new HumanoidModel<>(models.bakeLayer(layer)));
                }
            }
            BAKED.put(id, new Baked(worn, icons));
        });
    }

    @SubscribeEvent
    public static void itemColors(RegisterColorHandlersEvent.Item event) {
        Item[] dyeable = ForgeRegistries.ITEMS.getValues().stream()
                .filter(item -> item instanceof DyeableECArmorItem)
                .toArray(Item[]::new);
        if (dyeable.length > 0) {
            event.register((stack, tintIndex) -> tintIndex == 0 ? DyeableECArmorItem.colorOf(stack) : -1, dyeable);
        }
    }
}
