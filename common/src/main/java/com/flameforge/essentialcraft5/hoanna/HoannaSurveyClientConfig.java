package com.flameforge.essentialcraft5.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.config.ECConfig;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;

// 和 HoannaClientConfig 同一个 [hoanna] 小节，各自 push / pop，键不能重名。
// common 类，只有 ForgeConfigSpec；渲染每帧读的值在配置加载、重载时缓存进 volatile 字段。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class HoannaSurveyClientConfig {

    public static final boolean DEFAULT_SURVEY_BEAM = true;

    private static ForgeConfigSpec.BooleanValue surveyBeam;
    private static volatile boolean cachedSurveyBeam = DEFAULT_SURVEY_BEAM;

    private HoannaSurveyClientConfig() {
    }

    public static void define(ForgeConfigSpec.Builder builder) {
        builder.push("hoanna");
        surveyBeam = builder.comment(
                        "At night or during Darkness, draw a faint violet beam over the spot your Hoanna Survey Map points to "
                                + "(only you see it, only while you hold the map, only 32 to 512 blocks away).",
                        "夜里或黑暗天灾中，拿着绑定好的海纳尔勘测图时，在标的那一列画一道淡紫光柱（只有自己看得见，目标在 32~512 格时才画）")
                .define("survey_beam", DEFAULT_SURVEY_BEAM);
        builder.pop();
    }

    public static boolean surveyBeam() {
        return cachedSurveyBeam;
    }

    private static void refresh() {
        if (surveyBeam != null) {
            cachedSurveyBeam = ECConfig.getClient(surveyBeam);
        }
    }

    @SubscribeEvent
    public static void onHoannaSurveyConfigLoading(ModConfigEvent.Loading event) {
        if (ECConfig.isClientConfig(event.getConfig())) {
            refresh();
        }
    }

    @SubscribeEvent
    public static void onHoannaSurveyConfigReloading(ModConfigEvent.Reloading event) {
        if (ECConfig.isClientConfig(event.getConfig())) {
            refresh();
        }
    }
}
