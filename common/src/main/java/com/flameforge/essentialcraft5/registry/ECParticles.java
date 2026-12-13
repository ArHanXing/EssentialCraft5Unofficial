package com.flameforge.essentialcraft5.registry;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.neoforged.neoforge.registries.DeferredHolder;

// 每种粒子要有 assets/essentialcraft5/particles/<名字>.json，客户端在 RegisterParticleProvidersEvent 里登记 SpriteSet
// 能用原版粒子（尘埃、末地烛、电火花、带颜色的 DustParticleOptions）解决的就别加新类型
public final class ECParticles {

    private ECParticles() {
    }

    static void init() {
    }

    // overrideLimiter 为真时不受客户端「粒子：减少 / 最少」设置压制，原版只给少数几种开，一般填 false
    public static DeferredHolder<ParticleType<?>, SimpleParticleType> register(String name, boolean overrideLimiter) {
        return ECRegistries.PARTICLE_TYPES.register(name, () -> new SimpleParticleType(overrideLimiter));
    }
}
