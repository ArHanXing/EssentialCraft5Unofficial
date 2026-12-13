package com.flameforge.essentialcraft5.item.armor;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import org.jetbrains.annotations.Nullable;

// 两张贴图：护腿一张、其余一张，同原版 layer_2 / layer_1 和原作 getArmorTexture 的分法。
// modelArmorEC 是原作 ModelArmorEC 的形状（贴图 128×64，多了肩甲、胸前交叉带、头盔顶板和面罩），魔力防护、风法师套装用它。
// custom 要在客户端 ECArmorModels.register 按同一个 id 登记模型层。
// 这是通用类，服务端也会加载，所以只存 id，不存客户端的 ModelLayerLocation。
public record ArmorLook(ResourceLocation outer, ResourceLocation inner, @Nullable ResourceLocation model) {

    // 客户端用 MHSArmorModel 的三个模型层画
    public static final ResourceLocation MODEL_ARMOR_EC = EssentialCraft5.id("model_armor_ec");

    // 路径相对 assets/essentialcraft5/textures/，不带 .png
    public static ArmorLook vanilla(String outerPath, String innerPath) {
        return new ArmorLook(texture(outerPath), texture(innerPath), null);
    }

    public static ArmorLook modelArmorEC(String outerPath, String innerPath) {
        return new ArmorLook(texture(outerPath), texture(innerPath), MODEL_ARMOR_EC);
    }

    // 客户端要用同一个 id 登记模型层
    public static ArmorLook custom(ResourceLocation model, String outerPath, String innerPath) {
        return new ArmorLook(texture(outerPath), texture(innerPath), model);
    }

    public static ResourceLocation texture(String path) {
        return EssentialCraft5.id("textures/" + path + ".png");
    }

    public ResourceLocation texture(EquipmentSlot slot) {
        return slot == EquipmentSlot.LEGS ? inner : outer;
    }
}
