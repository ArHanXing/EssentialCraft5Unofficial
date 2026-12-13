package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.config.VfxClientConfig;

// 着色器、渲染类型、粒子、屏幕效果都在 client/vfx，自带事件订阅；这里只登记 CLIENT 配置 [vfx]，VfxClientConfig 放在 common
public final class ECVfx {

    private ECVfx() {
    }

    public static void init() {
        ECConfig.client(VfxClientConfig::define);
    }
}
