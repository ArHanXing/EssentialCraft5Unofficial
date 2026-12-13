package com.flameforge.essentialcraft5.item.attunement;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.data.StackData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

// rank 阶戳只升不降，升阶配方只读它（工作台查配方时没有玩家）；total 是累计，同调转移按它的一半算。
// v2 加的 scar、bosses、dealt 在 v1 的装备上读出来是 0，不迁移；没有这个键 = 0 阶 0 点。
public final class Attunement {

    public static final String TAG = EssentialCraft5.MODID + ":attunement";
    public static final String KEY_STAGE = "stage";
    public static final String KEY_POINTS = "points";
    public static final String KEY_TOTAL = "total";
    public static final String KEY_RANK = "rank";
    public static final String KEY_SCAR = "scar";
    public static final String KEY_BOSSES = "bosses";
    public static final String KEY_DEALT = "dealt";
    public static final String KEY_VERSION = "v";
    public static final int VERSION = 2;

    public static final int MAX_STAGE = 5;
    public static final int GLINT_STAGE = 3;

    private Attunement() {
    }

    @Nullable
    private static CompoundTag data(ItemStack stack) {
        CompoundTag root = StackData.peekOrNull(stack);
        return root != null && root.contains(TAG, Tag.TAG_COMPOUND) ? root.getCompound(TAG) : null;
    }

    // body 里改的是副本，要读 stack 的旧值先在外面读好
    private static void write(ItemStack stack, Consumer<CompoundTag> body) {
        StackData.edit(stack, TAG, tag -> {
            tag.putByte(KEY_VERSION, (byte) VERSION);
            body.accept(tag);
        });
    }

    public static int stage(ItemStack stack) {
        CompoundTag tag = data(stack);
        return tag == null ? 0 : Math.max(0, Math.min(MAX_STAGE, tag.getByte(KEY_STAGE)));
    }

    public static int points(ItemStack stack) {
        CompoundTag tag = data(stack);
        return tag == null ? 0 : Math.max(0, tag.getInt(KEY_POINTS));
    }

    public static int total(ItemStack stack) {
        CompoundTag tag = data(stack);
        return tag == null ? 0 : Math.max(0, tag.getInt(KEY_TOTAL));
    }

    public static int rankStamp(ItemStack stack) {
        CompoundTag tag = data(stack);
        return tag == null ? 0 : Math.max(0, tag.getByte(KEY_RANK));
    }

    public static int scar(ItemStack stack) {
        CompoundTag tag = data(stack);
        return tag == null ? 0 : Math.max(0, tag.getInt(KEY_SCAR));
    }

    public static int bosses(ItemStack stack) {
        CompoundTag tag = data(stack);
        return tag == null ? 0 : Math.max(0, tag.getInt(KEY_BOSSES));
    }

    public static long dealt(ItemStack stack) {
        CompoundTag tag = data(stack);
        return tag == null ? 0L : Math.max(0L, tag.getLong(KEY_DEALT));
    }

    public static int scarRoom(ItemStack stack) {
        if (!isMaxed(stack)) {
            return 0;
        }
        long cap = (long) GearGrowthConfig.scarMaxLevel() * GearGrowthConfig.scarPointsPerLevel();
        return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, cap - scar(stack)));
    }

    public static void addBossKill(ItemStack stack) {
        int bosses = (int) Math.min(Integer.MAX_VALUE, (long) bosses(stack) + 1);
        write(stack, tag -> tag.putInt(KEY_BOSSES, bosses));
    }

    public static void addDealt(ItemStack stack, long n) {
        if (n <= 0L) {
            return;
        }
        long total = dealt(stack);
        long sum = total > Long.MAX_VALUE - n ? Long.MAX_VALUE : total + n;
        write(stack, tag -> tag.putLong(KEY_DEALT, sum));
    }

    public static boolean hasData(ItemStack stack) {
        return data(stack) != null;
    }

    public static int maxStage(ItemStack stack) {
        AttunementFamily family = AttunementFamily.of(stack);
        return family == null ? 0 : family.maxStage();
    }

    public static int need(ItemStack stack) {
        AttunementFamily family = AttunementFamily.of(stack);
        return family == null ? 0 : need(family, stage(stack));
    }

    public static int need(AttunementFamily family, int stage) {
        return stage >= family.maxStage() ? 0 : AttunementConfig.threshold(stage);
    }

    public static boolean isFull(ItemStack stack) {
        int need = need(stack);
        return need > 0 && points(stack) >= need;
    }

    public static boolean isMaxed(ItemStack stack) {
        AttunementFamily family = AttunementFamily.of(stack);
        return family != null && stage(stack) >= family.maxStage();
    }

    // 取 min(GLINT_STAGE, 家族最高阶)：最高只有 2 阶的家族（魔力防护、余烬元素剑）满阶也要亮
    public static boolean hasGlint(ItemStack stack) {
        int stage = stage(stack);
        if (stage <= 0) {
            return false;
        }
        AttunementFamily family = AttunementFamily.of(stack);
        int need = family == null ? GLINT_STAGE : Math.min(GLINT_STAGE, family.maxStage());
        return stage >= need;
    }

    public static int addPoints(ItemStack stack, int n) {
        if (n <= 0) {
            return 0;
        }
        int need = need(stack);
        if (need <= 0) {
            int added = Math.min(n, scarRoom(stack));
            if (added <= 0) {
                return 0;
            }
            int scar = scar(stack) + added;
            int total = (int) Math.min(Integer.MAX_VALUE, (long) total(stack) + added);
            write(stack, tag -> {
                tag.putInt(KEY_SCAR, scar);
                tag.putInt(KEY_TOTAL, total);
            });
            return added;
        }
        int points = points(stack);
        int added = Math.min(n, need - points);
        if (added <= 0) {
            return 0;
        }
        int total = (int) Math.min(Integer.MAX_VALUE, (long) total(stack) + added);
        write(stack, tag -> {
            tag.putInt(KEY_POINTS, points + added);
            tag.putInt(KEY_TOTAL, total);
        });
        return added;
    }

    public static boolean stampRank(ItemStack stack, int rank) {
        if (rank <= rankStamp(stack)) {
            return false;
        }
        write(stack, tag -> tag.putByte(KEY_RANK, (byte) Math.min(Byte.MAX_VALUE, rank)));
        return true;
    }

    public static void set(ItemStack stack, int stage, int points) {
        AttunementFamily family = AttunementFamily.of(stack);
        int max = family == null ? MAX_STAGE : family.maxStage();
        int clampedStage = Math.max(0, Math.min(max, stage));
        int need = family == null ? AttunementConfig.threshold(clampedStage) : need(family, clampedStage);
        int clampedPoints = Math.max(0, Math.min(need, points));
        long floor = (long) AttunementConfig.cumulative(clampedStage) + clampedPoints;
        int total = (int) Math.min(Integer.MAX_VALUE, Math.max(total(stack), floor));
        write(stack, tag -> {
            tag.putByte(KEY_STAGE, (byte) clampedStage);
            tag.putInt(KEY_POINTS, clampedPoints);
            tag.putInt(KEY_TOTAL, total);
        });
    }

    public static ItemStack ascended(ItemStack stack) {
        ItemStack out = stack.copyWithCount(1);
        int stage = Math.min(MAX_STAGE, stage(stack) + 1);
        write(out, tag -> {
            tag.putByte(KEY_STAGE, (byte) stage);
            tag.putInt(KEY_POINTS, 0);
        });
        return out;
    }

    public static int transferAmount(ItemStack from, ItemStack to) {
        int half = total(from) / 2;
        int cap = 2 * AttunementConfig.threshold(0);
        int room = Math.max(0, need(to) - points(to));
        return Math.max(0, Math.min(Math.min(half, cap), room));
    }

    public static ItemStack cleared(ItemStack stack) {
        ItemStack out = stack.copy();
        if (data(out) != null) {
            StackData.edit(out, TAG, tag -> {
                tag.putInt(KEY_POINTS, 0);
                tag.putInt(KEY_TOTAL, 0);
                tag.remove(KEY_SCAR);
            });
        }
        return out;
    }

    public static ItemStack promoted(ItemStack from, ItemStack resultTemplate) {
        ItemStack out = resultTemplate.copy();
        if (!StackData.isPlain(from)) {
            ItemStack own = out;
            out = from.transmuteCopy(resultTemplate.getItem(), resultTemplate.getCount());
            out.applyComponents(own.getComponentsPatch());
            CompoundTag merged = StackData.peek(from).copy();
            merged.merge(StackData.peek(own));
            StackData.set(out, merged);
        }
        int rank = rankStamp(from);
        write(out, tag -> {
            tag.putByte(KEY_STAGE, (byte) 0);
            tag.putInt(KEY_POINTS, 0);
            tag.putInt(KEY_TOTAL, 0);
            tag.putByte(KEY_RANK, (byte) rank);
            tag.remove(KEY_SCAR);
            tag.remove(KEY_BOSSES);
            tag.remove(KEY_DEALT);
        });
        int gained = transferAmount(from, out);
        write(out, tag -> {
            tag.putInt(KEY_POINTS, gained);
            tag.putInt(KEY_TOTAL, gained);
        });
        return out;
    }

    public static int fullSetStage(LivingEntity entity, AttunementFamily family) {
        int min = Integer.MAX_VALUE;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (stack.isEmpty() || !stack.is(family.tag())) {
                return -1;
            }
            min = Math.min(min, stage(stack));
        }
        return min;
    }

    public static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
}
