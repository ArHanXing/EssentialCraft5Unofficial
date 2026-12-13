package com.flameforge.essentialcraft5.shim.core.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.flameforge.essentialcraft5.shim.client.ClientHooks;
import com.flameforge.essentialcraft5.shim.client.extensions.common.IClientItemExtensions;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.armortrim.ArmorTrim;

public final class ArmorRendering {
    private static final IClientItemExtensions VANILLA = () ->
            ((ItemRendererAccess) Minecraft.getInstance().getItemRenderer()).ec5$builtinRenderer();
    private static volatile Map<Item, IClientItemExtensions> extensions = Map.of();
    private static volatile Models models;

    private ArmorRendering() {}

    public static void register() {
        Map<Item, IClientItemExtensions> found = new HashMap<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item instanceof IClientItemExtensions.Provider provider) {
                provider.initializeClient(extension -> found.put(item, extension));
            }
        }
        extensions = Map.copyOf(found);
        found.forEach((item, extension) -> {
            // 只在原版进入 builtin/entity 渲染时才创建图标渲染器。
            BuiltinItemRendererRegistry.INSTANCE.register(item, (stack, context, pose, buffers, light, overlay) ->
                    extension.getCustomRenderer().renderByItem(stack, context, pose, buffers, light, overlay));
            ArmorRenderer.register(ArmorRendering::render, item);
        });
    }

    public static IClientItemExtensions extension(ItemStack stack) {
        return extensions.getOrDefault(stack.getItem(), VANILLA);
    }

    private record Pair(HumanoidModel<LivingEntity> inner, HumanoidModel<LivingEntity> outer) {
        private Pair(EntityModelSet set, ModelLayerLocation inner, ModelLayerLocation outer) {
            this(new HumanoidModel<>(set.bakeLayer(inner)), new HumanoidModel<>(set.bakeLayer(outer)));
        }
    }

    private record Models(Pair regular, Pair slim, Pair stand) {
        private HumanoidModel<LivingEntity> select(LivingEntity entity, EquipmentSlot slot) {
            Pair pair = entity instanceof ArmorStand ? stand
                    : entity instanceof AbstractClientPlayer player && player.getSkin().model() == PlayerSkin.Model.SLIM ? slim : regular;
            return slot == EquipmentSlot.LEGS ? pair.inner() : pair.outer();
        }
    }

    public static void bake(EntityModelSet set) {
        models = new Models(new Pair(set, ModelLayers.PLAYER_INNER_ARMOR, ModelLayers.PLAYER_OUTER_ARMOR),
                new Pair(set, ModelLayers.PLAYER_SLIM_INNER_ARMOR, ModelLayers.PLAYER_SLIM_OUTER_ARMOR),
                new Pair(set, ModelLayers.ARMOR_STAND_INNER_ARMOR, ModelLayers.ARMOR_STAND_OUTER_ARMOR));
    }

    // Fabric 提供的是实体姿势。部件显隐不在 copyPropertiesTo 复制范围内，要按当前装备槽重设。
    @SuppressWarnings("unchecked")
    public static <T extends LivingEntity> void pose(HumanoidModel<T> source, HumanoidModel<?> target, EquipmentSlot slot) {
        if (source != target) {
            source.copyPropertiesTo((HumanoidModel<T>) target);
        }
        target.setAllVisible(false);
        switch (slot) {
            case HEAD -> target.head.visible = target.hat.visible = true;
            case CHEST -> target.body.visible = target.leftArm.visible = target.rightArm.visible = true;
            case LEGS -> target.body.visible = target.leftLeg.visible = target.rightLeg.visible = true;
            case FEET -> target.leftLeg.visible = target.rightLeg.visible = true;
            default -> {}
        }
    }

    private static void render(PoseStack pose, MultiBufferSource buffers, ItemStack stack, LivingEntity entity,
                               EquipmentSlot slot, int light, HumanoidModel<LivingEntity> source) {
        if (!(stack.getItem() instanceof ArmorItem armor) || armor.getEquipmentSlot() != slot) {
            return;
        }
        if (models == null) {
            bake(Minecraft.getInstance().getEntityModels());
        }
        IClientItemExtensions ext = extension(stack);
        HumanoidModel<?> model = ext.getHumanoidArmorModel(entity, stack, slot, models.select(entity, slot));
        pose(source, model, slot);
        boolean inner = slot == EquipmentSlot.LEGS;
        int dye = ext.getDefaultDyeColor(stack);
        List<ArmorMaterial.Layer> layers = armor.getMaterial().value().layers();
        for (int i = 0; i < layers.size(); i++) {
            ArmorMaterial.Layer layer = layers.get(i);
            int tint = ext.getArmorLayerTintColor(stack, entity, layer, i, dye);
            if (tint != 0) {
                ResourceLocation texture = ClientHooks.getArmorTexture(entity, stack, layer, inner, slot);
                VertexConsumer out = buffers.getBuffer(RenderType.armorCutoutNoCull(texture));
                model.renderToBuffer(pose, out, light, OverlayTexture.NO_OVERLAY, tint);
            }
        }
        ArmorTrim trim = stack.get(DataComponents.TRIM);
        if (trim != null) {
            ResourceLocation id = slot == EquipmentSlot.LEGS
                    ? trim.innerTexture(armor.getMaterial()) : trim.outerTexture(armor.getMaterial());
            var sprite = Minecraft.getInstance().getModelManager().getAtlas(Sheets.ARMOR_TRIMS_SHEET).getSprite(id);
            VertexConsumer out = sprite.wrap(buffers.getBuffer(Sheets.armorTrimsSheet(trim.pattern().value().decal())));
            model.renderToBuffer(pose, out, light, OverlayTexture.NO_OVERLAY);
        }
        if (stack.hasFoil()) {
            model.renderToBuffer(pose, buffers.getBuffer(RenderType.armorEntityGlint()), light, OverlayTexture.NO_OVERLAY);
        }
    }
}
