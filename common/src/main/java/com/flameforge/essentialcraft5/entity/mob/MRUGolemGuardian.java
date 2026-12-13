package com.flameforge.essentialcraft5.entity.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

// 没有状态键的一律当没有守护：老存档的遗迹、指令建的、收容瓶放出来的都是这样；alwaysStay 默认就是 true，不能拿它判遗迹。
// 两团合并时已触发、已放弃优先，pending 不会带进别人的那团。
public final class MRUGolemGuardian {

    public static final String TAG_STATE = "guardian";
    public static final String TAG_ORIGIN = "guardian_origin";

    public enum State {
        NONE,
        PENDING,
        SPAWNED,
        ABANDONED;

        public boolean resolved() {
            return this == SPAWNED || this == ABANDONED;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static State byId(String id) {
            for (State state : values()) {
                if (state.id().equals(id)) {
                    return state;
                }
            }
            return NONE;
        }
    }

    public static final MRUGolemGuardian NONE = new MRUGolemGuardian(State.NONE, null);

    private final State state;
    @Nullable
    private final BlockPos origin;

    private MRUGolemGuardian(State state, @Nullable BlockPos origin) {
        this.state = state;
        this.origin = state == State.NONE ? null : origin;
    }

    public static MRUGolemGuardian pending(BlockPos origin) {
        return new MRUGolemGuardian(State.PENDING, origin.immutable());
    }

    public MRUGolemGuardian with(State next) {
        if (next == state) {
            return this;
        }
        return next == State.NONE ? NONE : new MRUGolemGuardian(next, origin);
    }

    public State state() {
        return state;
    }

    @Nullable
    public BlockPos origin() {
        return origin;
    }

    public boolean pending() {
        return state == State.PENDING;
    }

    // 只有对方在等时算放弃：对方的原位跟着被吞掉的那团没了
    public static MRUGolemGuardian merge(MRUGolemGuardian mine, MRUGolemGuardian theirs) {
        if (mine.state.resolved()) {
            return mine;
        }
        if (theirs.state.resolved()) {
            return theirs;
        }
        if (mine.state == State.PENDING) {
            return mine;
        }
        if (theirs.state == State.PENDING) {
            return theirs.with(State.ABANDONED);
        }
        return NONE;
    }

    public static MRUGolemGuardian load(CompoundTag tag) {
        if (!tag.contains(TAG_STATE, Tag.TAG_STRING)) {
            return NONE;
        }
        State state = State.byId(tag.getString(TAG_STATE));
        BlockPos origin = tag.contains(TAG_ORIGIN, Tag.TAG_COMPOUND) ? NbtUtils.readBlockPos(tag.getCompound(TAG_ORIGIN)) : null;
        if (state == State.NONE || (state == State.PENDING && origin == null)) {
            return NONE;
        }
        return new MRUGolemGuardian(state, origin);
    }

    // 没有守护时两个键都不写，和老存档的 NBT 一样
    public void save(CompoundTag tag) {
        if (state == State.NONE) {
            tag.remove(TAG_STATE);
            tag.remove(TAG_ORIGIN);
            return;
        }
        tag.putString(TAG_STATE, state.id());
        if (origin != null) {
            tag.put(TAG_ORIGIN, NbtUtils.writeBlockPos(origin));
        } else {
            tag.remove(TAG_ORIGIN);
        }
    }

    @Override
    public String toString() {
        return origin == null ? state.id() : state.id() + "@" + origin.toShortString();
    }
}
