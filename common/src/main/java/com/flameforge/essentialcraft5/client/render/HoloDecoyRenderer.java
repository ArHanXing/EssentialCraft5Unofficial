package com.flameforge.essentialcraft5.client.render;

import com.flameforge.essentialcraft5.entity.HoloDecoyEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

// 皮肤按主人 UUID 从玩家列表取，主人刚下线或离线服取不到时用这个 UUID 的默认皮肤。
// 诱饵的装备格服务端一直是空的，不画盔甲层和手持物品层。
public class HoloDecoyRenderer extends LivingEntityRenderer<HoloDecoyEntity, PlayerModel<HoloDecoyEntity>> {

    private final PlayerModel<HoloDecoyEntity> wide;
    private final PlayerModel<HoloDecoyEntity> slim;

    public HoloDecoyRenderer(EntityRendererProvider.Context context) {
        super(context, new GhostModel(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        this.wide = model;
        this.slim = new GhostModel(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
    }

    @Override
    public void render(HoloDecoyEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        model = isSlim(entity) ? slim : wide;
        model.rightArmPose = HumanoidModel.ArmPose.EMPTY;
        model.leftArmPose = HumanoidModel.ArmPose.EMPTY;
        super.render(entity, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(HoloDecoyEntity entity) {
        UUID id = entity.ownerId();
        PlayerInfo info = info(id);
        if (info != null) {
            return info.getSkin().texture();
        }
        return id != null ? DefaultPlayerSkin.get(id).texture() : DefaultPlayerSkin.getDefaultTexture();
    }

    @Override
    protected @Nullable RenderType getRenderType(HoloDecoyEntity entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        return bodyVisible || translucent ? HologramRenderer.ghost(getTextureLocation(entity)) : super.getRenderType(entity, bodyVisible, translucent, glowing);
    }

    // LivingEntityRenderer 对不是 Mob 的活体默认 64 格内一直显示名字
    @Override
    protected boolean shouldShowName(HoloDecoyEntity entity) {
        return false;
    }

    private static boolean isSlim(HoloDecoyEntity entity) {
        UUID id = entity.ownerId();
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

    static final class GhostModel extends PlayerModel<HoloDecoyEntity> {

        GhostModel(ModelPart root, boolean slim) {
            super(root, slim);
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer consumer, int light, int overlay, int color) {
            super.renderToBuffer(pose, consumer, light, overlay, HologramRenderer.scale(color, 1F, 1F, 1F, HologramRenderer.ALPHA));
        }
    }
}
