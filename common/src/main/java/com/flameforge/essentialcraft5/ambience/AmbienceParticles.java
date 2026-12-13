package com.flameforge.essentialcraft5.ambience;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.level.Level;

// 不引用客户端类，两端都能加载；客户端装上发光粒子的实现，没装时（专用服、GameTest）照原样走 Level#addParticle
public final class AmbienceParticles {

    @FunctionalInterface
    public interface Sink {
        void add(Level level, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz);
    }

    private static final Sink VANILLA = Level::addParticle;
    private static volatile Sink sink = VANILLA;

    private AmbienceParticles() {
    }

    public static void install(Sink custom) {
        sink = custom == null ? VANILLA : custom;
    }

    public static void add(Level level, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
        sink.add(level, type, x, y, z, vx, vy, vz);
    }

    public static void vanilla(Level level, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
        VANILLA.add(level, type, x, y, z, vx, vy, vz);
    }
}
