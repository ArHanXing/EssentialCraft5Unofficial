package com.flameforge.essentialcraft5.shim.fml.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.function.Supplier;

import com.flameforge.essentialcraft5.shim.api.distmarker.Dist;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.eventbus.api.IEventBus;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Mod {
    String value();

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.TYPE)
    @interface EventBusSubscriber {
        Dist[] value() default {Dist.CLIENT, Dist.DEDICATED_SERVER};

        String modid() default "";

        Bus bus() default Bus.FORGE;

        enum Bus {
            FORGE(() -> ShimLoading.GAME_BUS),
            MOD(() -> ShimLoading.MOD_BUS);

            private final Supplier<IEventBus> bus;

            Bus(Supplier<IEventBus> bus) {
                this.bus = bus;
            }

            public Supplier<IEventBus> bus() {
                return bus;
            }
        }
    }
}
