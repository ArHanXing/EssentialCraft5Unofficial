package com.flameforge.essentialcraft5.client.render.mob;

import com.flameforge.essentialcraft5.entity.mob.ECMonster;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import org.jetbrains.annotations.Nullable;

// 体型另乘实体的 getScale()：精英放大 1.15 倍是 ECMonster.getScale() 给的，碰撞箱和画面一起变，1.20.1 原版渲染器不读它。
// 要按实体状态换贴图、换精英判断、换颜色的，写子类覆盖对应方法。
public class ECMobRenderer<T extends Mob, M extends EntityModel<T>> extends MobRenderer<T, M> {

    private final String mobId;
    private final float baseShadow;
    private float baseScale = 1F;
    private boolean tinted;

    public ECMobRenderer(EntityRendererProvider.Context context, M model, float shadowRadius, String mobId) {
        super(context, model, shadowRadius);
        this.mobId = mobId;
        this.baseShadow = shadowRadius;
    }

    public String mobId() {
        return mobId;
    }

    public ECMobRenderer<T, M> withGlow() {
        addLayer(new MobGlowLayer<>(this));
        return this;
    }

    public ECMobRenderer<T, M> withElite() {
        addLayer(new MobEliteLayer<>(this));
        return this;
    }

    // 染色层排在所有叠层前面，发光、精英叠在染过色的身体上
    public ECMobRenderer<T, M> withTint() {
        if (!tinted) {
            tinted = true;
            layers.add(0, new MobTintLayer<>(this));
        }
        return this;
    }

    public ECMobRenderer<T, M> withScale(float scale) {
        this.baseScale = scale > 0F && Float.isFinite(scale) ? scale : 1F;
        return this;
    }

    protected ResourceLocation baseTexture(T entity) {
        return MobTextures.base(mobId);
    }

    public ResourceLocation glowTexture(T entity) {
        return MobTextures.glow(mobId);
    }

    public ResourceLocation eliteTexture(T entity) {
        return MobTextures.elite(mobId);
    }

    public boolean isElite(T entity) {
        return ECMonster.isElite(entity);
    }

    // 只在 withTint() 后生效
    public int tintColor(T entity) {
        return 0xFFFFFF;
    }

    public float glowAlpha(T entity, float partialTick) {
        return 1F;
    }

    public int glowColor(T entity) {
        return 0xFFFFFF;
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return baseTexture(entity);
    }

    /** 染色时身体由染色层画：看得见、不是半透明（隐身但旁观者能看见）的那一遍不画 */
    @Override
    protected @Nullable RenderType getRenderType(T entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        if (tinted && bodyVisible && !translucent) {
            return null;
        }
        return super.getRenderType(entity, bodyVisible, translucent, glowing);
    }

    @Override
    protected void scale(T entity, PoseStack pose, float partialTick) {
        float scale = baseScale * entity.getScale();
        pose.scale(scale, scale, scale);
    }

    @Override
    public void render(T entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        shadowRadius = baseShadow * baseScale * entity.getScale();
        super.render(entity, yaw, partialTick, pose, buffers, light);
    }
}
