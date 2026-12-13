package com.flameforge.essentialcraft5.client.render;

import com.flameforge.essentialcraft5.entity.PlayerCloneEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

// 皮肤取不到（下线了、离线服）时用这个 UUID 的默认皮肤：原作直接用 getPlayerInfo 的返回值，玩家一下线就崩客户端。
// 盔甲层只把渲染类型换成半透明的，纹饰和附魔光效不画。
public class PlayerCloneRenderer extends MobRenderer<PlayerCloneEntity, PlayerModel<PlayerCloneEntity>> {

    private final PlayerModel<PlayerCloneEntity> wide;
    private final PlayerModel<PlayerCloneEntity> slim;

    public PlayerCloneRenderer(EntityRendererProvider.Context context) {
        super(context, new GhostPlayerModel(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        this.wide = model;
        this.slim = new GhostPlayerModel(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        addLayer(new GhostArmorLayer(this, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context));
        addLayer(new GhostItemLayer(this, context));
    }

    @Override
    public void render(PlayerCloneEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        model = isSlim(entity) ? slim : wide;
        model.rightArmPose = entity.getMainHandItem().isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        model.leftArmPose = entity.getOffhandItem().isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        super.render(entity, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(PlayerCloneEntity entity) {
        UUID id = entity.clonedPlayer();
        PlayerInfo info = info(id);
        if (info != null) {
            return info.getSkin().texture();
        }
        return id != null ? DefaultPlayerSkin.get(id).texture() : DefaultPlayerSkin.getDefaultTexture();
    }

    @Override
    protected @Nullable RenderType getRenderType(PlayerCloneEntity entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        return bodyVisible || translucent ? HologramRenderer.ghost(getTextureLocation(entity)) : super.getRenderType(entity, bodyVisible, translucent, glowing);
    }

    private static boolean isSlim(PlayerCloneEntity entity) {
        UUID id = entity.clonedPlayer();
        PlayerInfo info = info(id);
        if (info != null) {
            return info.getSkin().model() == PlayerSkin.Model.SLIM;
        }
        return id != null && DefaultPlayerSkin.get(id).model() == PlayerSkin.Model.SLIM;
    }

    @Nullable
    private static PlayerInfo info(@Nullable UUID id) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return id == null || connection == null ? null : connection.getPlayerInfo(id);
    }

    static final class GhostPlayerModel extends PlayerModel<PlayerCloneEntity> {

        GhostPlayerModel(ModelPart root, boolean slim) {
            super(root, slim);
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer consumer, int light, int overlay, int color) {
            super.renderToBuffer(pose, consumer, light, overlay, HologramRenderer.scale(color, 1F, 1F, 1F, HologramRenderer.ALPHA));
        }
    }

    static final class GhostArmorLayer extends HumanoidArmorLayer<PlayerCloneEntity, PlayerModel<PlayerCloneEntity>, HumanoidModel<PlayerCloneEntity>> {

        private static final EquipmentSlot[] ORDER = {EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.HEAD};
        private final HumanoidModel<PlayerCloneEntity> inner;
        private final HumanoidModel<PlayerCloneEntity> outer;

        GhostArmorLayer(RenderLayerParent<PlayerCloneEntity, PlayerModel<PlayerCloneEntity>> parent, HumanoidModel<PlayerCloneEntity> inner,
                        HumanoidModel<PlayerCloneEntity> outer, EntityRendererProvider.Context context) {
            super(parent, inner, outer, context.getModelManager());
            this.inner = inner;
            this.outer = outer;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, PlayerCloneEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            for (EquipmentSlot slot : ORDER) {
                ItemStack stack = entity.getItemBySlot(slot);
                if (!(stack.getItem() instanceof ArmorItem armor) || armor.getEquipmentSlot() != slot) {
                    continue;
                }
                HumanoidModel<PlayerCloneEntity> base = slot == EquipmentSlot.LEGS ? inner : outer;
                getParentModel().copyPropertiesTo(base);
                setPartVisibility(base, slot);
                Model model = getArmorModelHook(entity, stack, slot, base);
                IClientItemExtensions extensions = IClientItemExtensions.of(stack);
                extensions.setupModelAnimations(entity, stack, slot, model, limbSwing, limbSwingAmount, partialTick, ageInTicks, netHeadYaw, headPitch);
                int fallback = extensions.getDefaultDyeColor(stack);
                List<ArmorMaterial.Layer> layers = armor.getMaterial().value().layers();
                for (int i = 0; i < layers.size(); i++) {
                    ArmorMaterial.Layer layer = layers.get(i);
                    int tint = extensions.getArmorLayerTintColor(stack, entity, layer, i, fallback);
                    if (tint != 0) {
                        draw(pose, buffers, light, model, ClientHooks.getArmorTexture(entity, stack, layer, slot == EquipmentSlot.LEGS, slot), tint);
                    }
                }
            }
        }

        private static void draw(PoseStack pose, MultiBufferSource buffers, int light, Model model, ResourceLocation texture, int tint) {
            model.renderToBuffer(pose, buffers.getBuffer(HologramRenderer.ghost(texture)), light, OverlayTexture.NO_OVERLAY,
                    FastColor.ARGB32.color(FastColor.as8BitChannel(HologramRenderer.ALPHA), tint));
        }
    }

    static final class GhostItemLayer extends ItemInHandLayer<PlayerCloneEntity, PlayerModel<PlayerCloneEntity>> {

        GhostItemLayer(RenderLayerParent<PlayerCloneEntity, PlayerModel<PlayerCloneEntity>> parent, EntityRendererProvider.Context context) {
            super(parent, context.getItemInHandRenderer());
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, PlayerCloneEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            MultiBufferSource faded = type -> new FadedConsumer(buffers.getBuffer(type));
            super.render(pose, faded, light, entity, limbSwing, limbSwingAmount, partialTick, ageInTicks, netHeadYaw, headPitch);
        }
    }

    private record FadedConsumer(VertexConsumer delegate) implements VertexConsumer {

        private static int fade(int alpha) {
            return Math.round(alpha * HologramRenderer.ALPHA);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            delegate.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            delegate.setColor(red, green, blue, fade(alpha));
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            delegate.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            delegate.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            delegate.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            delegate.setNormal(x, y, z);
            return this;
        }
    }
}
