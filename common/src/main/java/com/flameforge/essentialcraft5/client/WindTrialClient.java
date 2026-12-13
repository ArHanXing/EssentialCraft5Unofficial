package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.client.hoanna.HoannaClientEvents;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;

// 只在客户端经 DistExecutor 调，专用服不会加载这个类
public final class WindTrialClient {

    private WindTrialClient() {
    }

    public static boolean hoannaDarkness() {
        return HoannaClientEvents.inHoanna() && HoannaClientEvents.current() == HoannaEvent.DARKNESS;
    }
}
