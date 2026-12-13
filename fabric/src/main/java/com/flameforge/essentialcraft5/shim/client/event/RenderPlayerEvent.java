package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.player.Player;

public abstract class RenderPlayerEvent extends PlayerEvent {
    private final float partialTick;
    private final PoseStack poseStack;
    private final MultiBufferSource buffers;
    private final int packedLight;

    private RenderPlayerEvent(Player player, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        super(player);
        this.partialTick = partialTick;
        this.poseStack = poseStack;
        this.buffers = buffers;
        this.packedLight = packedLight;
    }

    public float getPartialTick() {
        return partialTick;
    }

    public PoseStack getPoseStack() {
        return poseStack;
    }

    public MultiBufferSource getMultiBufferSource() {
        return buffers;
    }

    public int getPackedLight() {
        return packedLight;
    }

    public static final class Post extends RenderPlayerEvent {
        public Post(Player player, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
            super(player, partialTick, poseStack, buffers, packedLight);
        }
    }
}
