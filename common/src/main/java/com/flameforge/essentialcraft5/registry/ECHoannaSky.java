package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.hoanna.HoannaClientConfig;

// 这里只登记 CLIENT 配置 [hoanna]；天空、雾、光照图、事件画面都在 client/hoanna 下，自带 EventBusSubscriber。
// 数值和纯函数全在 common 的 hoanna/HoannaVisuals，HoannaVisualTests 守着。
// 只用 Forge 标准事件（IForgeDimensionSpecialEffects、ViewportEvent、RenderLevelStageEvent、RegisterGuiOverlaysEvent），
// 不写 mixin、不检测任何模组：和远景、光影、别家雾模组叠加时各做各的。
public final class ECHoannaSky {

    private ECHoannaSky() {
    }

    public static void init() {
        ECConfig.client(HoannaClientConfig::define);
    }
}
