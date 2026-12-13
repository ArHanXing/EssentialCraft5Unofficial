package com.flameforge.essentialcraft5.entity.anim;

import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Entity;

import java.util.Arrays;

// 不加 GeckoLib、不加包：起第几段走原版的实体事件包，一个字节
// 第 i 段 = EVENT_BASE + i：原版 1.20.1 的实体事件号用到 63，handleEntityEvent 按实体类各管各的，本模组的怪先拦下自己的号
public final class MobAnimStates {

    public static final byte EVENT_BASE = 100;
    public static final int MAX_SLOTS = 24;

    private final AnimationState[] states;
    private final int[] channels;
    private boolean frozen;

    public MobAnimStates(int slots) {
        if (slots < 1 || slots > MAX_SLOTS) {
            throw new IllegalArgumentException("动画段数要在 1~" + MAX_SLOTS + " 之间：" + slots);
        }
        states = new AnimationState[slots];
        for (int i = 0; i < slots; i++) {
            states[i] = new AnimationState();
        }
        channels = new int[slots];
    }

    public MobAnimStates channel(int slot, int channel) {
        check(slot);
        channels[slot] = Math.max(0, channel);
        return this;
    }

    public int size() {
        return states.length;
    }

    public AnimationState get(int slot) {
        check(slot);
        return states[slot];
    }

    public static byte eventId(int slot) {
        if (slot < 0 || slot >= MAX_SLOTS) {
            throw new IllegalArgumentException("动画段号超出范围：" + slot);
        }
        return (byte) (EVENT_BASE + slot);
    }

    public static int slotOf(byte eventId) {
        int slot = eventId - EVENT_BASE;
        return slot >= 0 && slot < MAX_SLOTS ? slot : -1;
    }

    public void play(Entity entity, int slot) {
        check(slot);
        if (entity.level().isClientSide) {
            start(slot, entity.tickCount);
        } else {
            entity.level().broadcastEntityEvent(entity, eventId(slot));
        }
    }

    public boolean handle(byte eventId, int tickCount) {
        int slot = slotOf(eventId);
        if (slot < 0 || slot >= states.length) {
            return false;
        }
        start(slot, tickCount);
        return true;
    }

    public void start(int slot, int tickCount) {
        check(slot);
        int channel = channels[slot];
        if (channel > 0) {
            for (int i = 0; i < states.length; i++) {
                if (i != slot && channels[i] == channel) {
                    states[i].stop();
                }
            }
        }
        states[slot].start(tickCount);
    }

    public void animateWhen(int slot, boolean condition, int tickCount) {
        get(slot).animateWhen(condition, tickCount);
    }

    public void stop(int slot) {
        get(slot).stop();
    }

    public void stopAll() {
        Arrays.stream(states).forEach(AnimationState::stop);
    }

    public void freeze(boolean value) {
        frozen = value;
    }

    public float speed() {
        return frozen ? 0F : 1F;
    }

    private void check(int slot) {
        if (slot < 0 || slot >= states.length) {
            throw new IllegalArgumentException("动画段号超出范围：" + slot + "（共 " + states.length + " 段）");
        }
    }
}
