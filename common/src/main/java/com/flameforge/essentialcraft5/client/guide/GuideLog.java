package com.flameforge.essentialcraft5.client.guide;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import com.flameforge.essentialcraft5.EssentialCraft5;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

// 内容问题是在排版和渲染路径上发现的，窗口一缩放就重排、搜索一次就解析全书，不去重的话一个写错的键能刷几百行
// 资源重载时清空，改完内容重载一次就能重新看到还剩哪些问题
@OnlyIn(Dist.CLIENT)
final class GuideLog {

    private static final Set<String> SEEN = ConcurrentHashMap.newKeySet();

    private GuideLog() {}

    // 同一个问题每次调用都要算出同一个 key
    static void warnOnce(String key, String message) {
        if (SEEN.add(key)) {
            EssentialCraft5.LOGGER.warn("[指南] {}", message);
        }
    }

    static void reset() {
        SEEN.clear();
    }
}
