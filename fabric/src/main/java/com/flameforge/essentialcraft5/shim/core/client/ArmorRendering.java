package com.flameforge.essentialcraft5.shim.core.client;

import java.util.HashMap;
import java.util.Map;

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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.DyeableLeatherItem;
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
                    : entity instanceof AbstractClientPlayer player && "slim".equals(player.getModelName()) ? slim : regular;
            return slot == EquipmentSlot.LEGS ? pair.inner() : pair.outer();
        }
    }

    public static void bake(EntityModelSet set) {
        models = new Models(new Pair(set, ModelLayers.PLAYER_INNER_ARMOR, ModelLayers.PLAYER_OUTER_ARMOR),
                new Pair(set, ModelLayers.PLAYER_SLIM_INNER_ARMOR, ModelLayers.PLAYER_SLIM_OUTER_ARMOR),
                new Pair(set, ModelLayers.ARMOR_STAND_INNER_ARMOR, ModelLayers.ARMOR_STAND_OUTER_ARMOR));
    }

    public static HumanoidModel<?> model(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> base) {
        HumanoidModel<?> selected = extension(stack).getHumanoidArmorModel(entity, stack, slot, base);
        pose(base, selected, slot);
        return selected;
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
        if (armor instanceof DyeableLeatherItem dyeable) {
            layer(model, pose, buffers, light, texture(entity, stack, slot, null), dyeable.getColor(stack));
            layer(model, pose, buffers, light, texture(entity, stack, slot, "overlay"), -1);
        } else {
            layer(model, pose, buffers, light, texture(entity, stack, slot, null), -1);
        }
        ArmorTrim trim = ArmorTrim.getTrim(entity.level().registryAccess(), stack).orElse(null);
        if (trim != null) {
            ResourceLocation id = slot == EquipmentSlot.LEGS
                    ? trim.innerTexture(armor.getMaterial()) : trim.outerTexture(armor.getMaterial());
            var sprite = Minecraft.getInstance().getModelManager().getAtlas(Sheets.ARMOR_TRIMS_SHEET).getSprite(id);
            VertexConsumer out = sprite.wrap(buffers.getBuffer(Sheets.armorTrimsSheet()));
            model.renderToBuffer(pose, out, light, OverlayTexture.NO_OVERLAY, 1F, 1F, 1F, 1F);
        }
        if (stack.hasFoil()) {
            model.renderToBuffer(pose, buffers.getBuffer(RenderType.armorEntityGlint()), light, OverlayTexture.NO_OVERLAY, 1F, 1F, 1F, 1F);
        }
    }

    public static ResourceLocation texture(LivingEntity entity, ItemStack stack, EquipmentSlot slot, String overlay) {
        String custom = stack.getItem().getArmorTexture(stack, entity, slot, overlay);
        if (custom != null) {
            return new ResourceLocation(custom);
        }
        ArmorItem armor = (ArmorItem) stack.getItem();
        ResourceLocation material = new ResourceLocation(armor.getMaterial().getName());
        String suffix = overlay == null ? "" : "_" + overlay;
        return new ResourceLocation(material.getNamespace(), "textures/models/armor/" + material.getPath()
                + "_layer_" + (slot == EquipmentSlot.LEGS ? 2 : 1) + suffix + ".png");
    }

    private static void layer(HumanoidModel<?> model, PoseStack pose, MultiBufferSource buffers,
                              int light, ResourceLocation texture, int color) {
        VertexConsumer out = buffers.getBuffer(RenderType.armorCutoutNoCull(texture));
        model.renderToBuffer(pose, out, light, OverlayTexture.NO_OVERLAY,
                (color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, 1F);
    }
}
