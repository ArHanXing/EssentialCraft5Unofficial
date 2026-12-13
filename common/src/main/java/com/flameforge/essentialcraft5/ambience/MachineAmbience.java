package com.flameforge.essentialcraft5.ambience;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

// 只在客户端跑，但只用 Level 上两端通用的 playLocalSound、addParticle，这个包里没有客户端专属的类，专用服加载也没事。
// 环形底噪是 machine_sounds.py 合成的 1.1 秒片段，内容周期正好 1 秒、首尾各 0.1 秒淡入淡出；每 LOOP_TICKS 刻重播一次，
// 相邻两段在接缝处叠 0.1 秒，淡入淡出之和恒为 1，听起来是连续的，所以音高必须是 1。
// 机器停了以后最多还会响完手上这一段（不到 1 秒）。
public final class MachineAmbience {

    /** 环形片段的重播间隔，和合成脚本里的周期一致（1.0 秒） */
    public static final int LOOP_TICKS = 20;
    public static final double RANGE = 24.0D;

    private MachineAmbience() {
    }

    @FunctionalInterface
    public interface Fx {
        void spawn(Level level, double x, double y, double z, RandomSource random);
    }

    public static final class State {
        private long loopAt;
    }

    private record Accent(Supplier<SoundEvent> sound, float perSecond, float volume, float pitchLow, float pitchHigh) {
    }

    private record Spark(float perSecond, double height, Fx fx) {
    }

    /** 一类机器的氛围。创建后不可变，可以放在静态字段里多台机器共用 */
    public static final class Profile {
        private final Supplier<SoundEvent> loop;
        private final float loopVolume;
        private final List<Accent> accents;
        private final List<Spark> sparks;

        private Profile(Builder builder) {
            this.loop = builder.loop;
            this.loopVolume = builder.loopVolume;
            this.accents = List.copyOf(builder.accents);
            this.sparks = List.copyOf(builder.sparks);
        }

        public static Builder builder() {
            return new Builder();
        }

        public void tick(Level level, BlockPos pos, State state) {
            float volumeScale = MachineAmbienceConfig.sounds() ? MachineAmbienceConfig.volume() : 0.0F;
            boolean particlesOn = MachineAmbienceConfig.particles();
            if (volumeScale <= 0.0F && !particlesOn) {
                return;
            }
            double x = pos.getX() + 0.5D;
            double y = pos.getY() + 0.5D;
            double z = pos.getZ() + 0.5D;
            if (level.getNearestPlayer(x, y, z, RANGE, false) == null) {
                return;
            }
            RandomSource random = level.random;
            if (volumeScale > 0.0F && loop != null) {
                long now = level.getGameTime();
                if (now >= state.loopAt) {
                    // 没连着上一段播（刚开机、卡过顿）就从现在起算，否则接着上一段的节拍
                    state.loopAt = (now - state.loopAt > 5L ? now : state.loopAt) + LOOP_TICKS;
                    level.playLocalSound(x, y, z, loop.get(), SoundSource.BLOCKS, loopVolume * volumeScale, 1.0F, false);
                }
            }
            for (Accent accent : volumeScale > 0.0F ? accents : List.<Accent>of()) {
                if (random.nextFloat() < accent.perSecond / 20.0F) {
                    float pitch = accent.pitchLow + random.nextFloat() * (accent.pitchHigh - accent.pitchLow);
                    level.playLocalSound(x + (random.nextDouble() - 0.5D) * 0.8D, y + (random.nextDouble() - 0.5D) * 0.8D,
                            z + (random.nextDouble() - 0.5D) * 0.8D, accent.sound.get(), SoundSource.BLOCKS, accent.volume * volumeScale, pitch, false);
                }
            }
            for (Spark spark : particlesOn ? sparks : List.<Spark>of()) {
                if (random.nextFloat() < spark.perSecond / 20.0F) {
                    spark.fx.spawn(level, x, pos.getY() + spark.height, z, random);
                }
            }
        }
    }

    public static final class Builder {
        private Supplier<SoundEvent> loop;
        private float loopVolume;
        private final List<Accent> accents = new ArrayList<>();
        private final List<Spark> sparks = new ArrayList<>();

        private Builder() {
        }

        public Builder loop(Supplier<SoundEvent> sound, float volume) {
            this.loop = sound;
            this.loopVolume = volume;
            return this;
        }

        public Builder accent(Supplier<SoundEvent> sound, float perSecond, float volume, float pitchLow, float pitchHigh) {
            accents.add(new Accent(sound, perSecond, volume, pitchLow, pitchHigh));
            return this;
        }

        public Builder spark(float perSecond, double height, Fx fx) {
            sparks.add(new Spark(perSecond, height, fx));
            return this;
        }

        public Profile build() {
            return new Profile(this);
        }
    }
}
