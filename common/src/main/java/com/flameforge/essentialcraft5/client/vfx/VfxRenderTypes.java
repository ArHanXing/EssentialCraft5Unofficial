package com.flameforge.essentialcraft5.client.vfx;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;

// 继承 RenderType 只为拿到 protected 的状态常量。完整画法画进粒子缓冲，Fabulous 画质下才和半透明方块正确合成。
// VfxDraw 对每个顶点把位置、颜色、贴图坐标、覆盖层、光照、法线全写一遍：原版顶点缓冲跳过格式里没有的元素，一套写法通吃稳妥画法的三种格式。
public final class VfxRenderTypes extends RenderType {

    // 0 position_color_tex、1 信标光柱、2 发光眼睛层。默认 2：在两款常见光影包下对照过，0 两款都坏（发绿、只剩细线），
    // 1 在其中一款下泛光过曝、柔光变成一层层硬边的罩子；2 两款都正常，最接近完整画法。
    public static int safeVariant = 2;
    public static final int SAFE_VARIANTS = 3;

    private static final ShaderStateShard VFX_SHADER = new ShaderStateShard(VfxShaders::vfx);
    private static final ShaderStateShard DISTORT_SHADER = new ShaderStateShard(VfxShaders::distort);
    private static final EmptyTextureStateShard ATLAS_TEXTURE = new EmptyTextureStateShard(
            () -> RenderSystem.setShaderTexture(0, VfxAtlas.textureId()), () -> {
    });
    private static final EmptyTextureStateShard SCENE_TEXTURE = new EmptyTextureStateShard(VfxRenderTypes::bindScene, () -> {
    });

    public static final RenderType ADD = create(EssentialCraft5.MODID + ":vfx_add", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
            VertexFormat.Mode.QUADS, 1 << 16, false, false,
            CompositeState.builder()
                    .setShaderState(VFX_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .setOutputState(PARTICLES_TARGET)
                    .createCompositeState(false));

    /**
     * 完整画法：烟团这一路。1.20.1 画的时候 vfx.json 里的加色 blend 会盖掉这里的半透明，烟实际是加色、看着是白雾，
     * 各处的浓淡都是照那个样子调的；1.21.1 的原版不再套着色器自带的 blend，这里直接写成加色，样子才和原来一样
     */
    public static final RenderType ALPHA = create(EssentialCraft5.MODID + ":vfx_alpha", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
            VertexFormat.Mode.QUADS, 1 << 14, false, false,
            CompositeState.builder()
                    .setShaderState(VFX_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .setOutputState(PARTICLES_TARGET)
                    .createCompositeState(false));

    public static final RenderType DISTORT = create(EssentialCraft5.MODID + ":vfx_distort", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
            VertexFormat.Mode.QUADS, 1 << 13, false, false,
            CompositeState.builder()
                    .setShaderState(DISTORT_SHADER)
                    .setTextureState(SCENE_TEXTURE)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    public static final RenderType SCREEN_SHADE = create(EssentialCraft5.MODID + ":vfx_screen_shade", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 256, false, false,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .setOutputState(PARTICLES_TARGET)
                    .createCompositeState(false));

    public static final RenderType SCREEN_LINES = create(EssentialCraft5.MODID + ":vfx_screen_lines", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.TRIANGLES, 2048, false, false,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .setOutputState(PARTICLES_TARGET)
                    .createCompositeState(false));

    private static final RenderType[] SAFE_ADD = new RenderType[SAFE_VARIANTS];
    private static final RenderType[] SAFE_ALPHA = new RenderType[SAFE_VARIANTS];

    static {
        ShaderStateShard[] shaders = {new ShaderStateShard(GameRenderer::getPositionTexColorShader), RENDERTYPE_BEACON_BEAM_SHADER, RENDERTYPE_EYES_SHADER};
        VertexFormat[] formats = {DefaultVertexFormat.POSITION_TEX_COLOR, DefaultVertexFormat.BLOCK, DefaultVertexFormat.NEW_ENTITY};
        for (int i = 0; i < SAFE_VARIANTS; i++) {
            SAFE_ADD[i] = create(EssentialCraft5.MODID + ":vfx_safe_add_" + i, formats[i], VertexFormat.Mode.QUADS, 1 << 16, false, false,
                    CompositeState.builder()
                            .setShaderState(shaders[i])
                            .setTextureState(ATLAS_TEXTURE)
                            .setTransparencyState(LIGHTNING_TRANSPARENCY)
                            .setWriteMaskState(COLOR_WRITE)
                            .setCullState(NO_CULL)
                            .setOutputState(PARTICLES_TARGET)
                            .createCompositeState(false));
            SAFE_ALPHA[i] = create(EssentialCraft5.MODID + ":vfx_safe_alpha_" + i, formats[i], VertexFormat.Mode.QUADS, 1 << 14, false, false,
                    CompositeState.builder()
                            .setShaderState(shaders[i])
                            .setTextureState(ATLAS_TEXTURE)
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setWriteMaskState(COLOR_WRITE)
                            .setCullState(NO_CULL)
                            .setOutputState(PARTICLES_TARGET)
                            .createCompositeState(false));
        }
    }

    private VfxRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize, boolean affectsCrumbling,
                           boolean sortOnUpload, Runnable setup, Runnable clear) {
        super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setup, clear);
    }

    public static RenderType additive(boolean safe) {
        return safe ? SAFE_ADD[Math.floorMod(safeVariant, SAFE_VARIANTS)] : ADD;
    }

    public static RenderType translucent(boolean safe) {
        return safe ? SAFE_ALPHA[Math.floorMod(safeVariant, SAFE_VARIANTS)] : ALPHA;
    }

    static RenderType[] all() {
        RenderType[] out = new RenderType[3 + SAFE_VARIANTS * 2];
        out[0] = DISTORT;
        out[1] = ALPHA;
        out[2] = ADD;
        for (int i = 0; i < SAFE_VARIANTS; i++) {
            out[3 + i * 2] = SAFE_ALPHA[i];
            out[4 + i * 2] = SAFE_ADD[i];
        }
        return out;
    }

    private static void bindScene() {
        RenderSystem.setShaderTexture(0, VfxScreen.sceneTextureId());
        ShaderInstance shader = VfxShaders.distort();
        if (shader != null) {
            // 原版的 ScreenSize 是窗口尺寸；录制、截图时主帧缓冲可能和窗口不一样大，按主帧缓冲算屏幕坐标
            var target = Minecraft.getInstance().getMainRenderTarget();
            shader.safeGetUniform("TargetSize").set((float) target.width, (float) target.height);
        }
    }
}
