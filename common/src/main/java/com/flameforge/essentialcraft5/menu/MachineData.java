package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.blockentity.MRUBlockEntity;
import com.flameforge.essentialcraft5.espe.ESPEStorage;
import com.flameforge.essentialcraft5.mru.MRUBalance;
import com.flameforge.essentialcraft5.mru.MRULink;
import net.minecraft.world.inventory.ContainerData;
import org.jetbrains.annotations.Nullable;

import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

// 原版菜单数据包按 short 传值，超过 32767 会被截断，MRU 上限动辄上万到百万，所以大数拆成低、高 16 位两格，小数用 ×100 定点再拆。
// 平衡值传 float 的原始位，原样还原，冰冻、纯净、混沌的判断才和服务端一致；ESPE 那 4 格追加在额外数值之后，额外数值的序号不受影响。
// ×100 定点放进 int 最多约 2147 万，带 ESPE 界面的机器 max_espe 上限不能超过 MAX_SYNCED_ESPE。
// 两端必须用成对的工厂方法、额外数值个数一致：格数对不上时客户端收到多出来的那格会抛越界异常断线。
public class MachineData implements ContainerData {

    private static final int MRU = 0;
    private static final int MAX_MRU = 2;
    private static final int BALANCE = 4;
    private static final int LINK = 6;
    public static final int BASE_COUNT = 7;
    public static final int ESPE_COUNT = 4;
    public static final double FIXED_SCALE = 100D;
    // ×100 以后要放进 int（最大约 21474836.47），取整到 2100 万；有 ESPE 界面的机器把 max_espe 配置上限设成它
    public static final double MAX_SYNCED_ESPE = 21_000_000D;

    @Nullable
    private final MRUBlockEntity blockEntity;
    private final IntSupplier[] extras;
    private final int extraCount;
    private final boolean espe;
    private final int[] clientValues;

    private MachineData(@Nullable MRUBlockEntity blockEntity, IntSupplier[] extras, int extraCount, boolean espe) {
        this.blockEntity = blockEntity;
        this.extras = extras;
        this.extraCount = extraCount;
        this.espe = espe;
        this.clientValues = blockEntity == null ? new int[BASE_COUNT + extraCount + (espe ? ESPE_COUNT : 0)] : null;
    }

    public static MachineData server(MRUBlockEntity blockEntity, IntSupplier... extras) {
        return new MachineData(blockEntity, extras, extras.length, false);
    }

    public static MachineData serverWithESPE(MRUBlockEntity blockEntity, IntSupplier... extras) {
        return new MachineData(blockEntity, extras, extras.length, true);
    }

    // extraCount 要和服务端的 extras 个数一致
    public static MachineData client(int extraCount) {
        return new MachineData(null, new IntSupplier[0], extraCount, false);
    }

    // extraCount 是服务端 extras 的个数，不含 ESPE 那 4 格
    public static MachineData clientWithESPE(int extraCount) {
        return new MachineData(null, new IntSupplier[0], extraCount, true);
    }

    public static IntSupplier[] wide(IntSupplier value) {
        return new IntSupplier[] {() -> low(value.getAsInt()), () -> high(value.getAsInt())};
    }

    public static IntSupplier[] wideFixed(DoubleSupplier value) {
        return wide(() -> toFixed(value.getAsDouble()));
    }

    @Override
    public int get(int index) {
        if (blockEntity == null) {
            return clientValues[index];
        }
        return switch (index) {
            case MRU -> low(blockEntity.getMRUStorage().getMRU());
            case MRU + 1 -> high(blockEntity.getMRUStorage().getMRU());
            case MAX_MRU -> low(blockEntity.getMRUStorage().getMaxMRU());
            case MAX_MRU + 1 -> high(blockEntity.getMRUStorage().getMaxMRU());
            case BALANCE -> low(Float.floatToRawIntBits(blockEntity.getMRUStorage().getBalance()));
            case BALANCE + 1 -> high(Float.floatToRawIntBits(blockEntity.getMRUStorage().getBalance()));
            case LINK -> blockEntity.getLinkStatus().ordinal();
            default -> index < espeIndex() ? extras[index - BASE_COUNT].getAsInt() : serverESPE(index - espeIndex());
        };
    }

    private int serverESPE(int slot) {
        ESPEStorage storage = blockEntity.getESPEStorage();
        if (storage == null) {
            return 0;
        }
        int value = toFixed(slot < 2 ? storage.getESPE() : storage.getMaxESPE());
        return (slot & 1) == 0 ? low(value) : high(value);
    }

    @Override
    public void set(int index, int value) {
        if (clientValues != null) {
            clientValues[index] = value;
        }
    }

    @Override
    public int getCount() {
        return BASE_COUNT + extraCount + (espe ? ESPE_COUNT : 0);
    }

    public int mru() {
        return join(get(MRU), get(MRU + 1));
    }

    public int maxMRU() {
        return join(get(MAX_MRU), get(MAX_MRU + 1));
    }

    public float balance() {
        return MRUBalance.clamp(Float.intBitsToFloat(join(get(BALANCE), get(BALANCE + 1))));
    }

    public MRULink.Status linkStatus() {
        return MRULink.Status.byId(get(LINK));
    }

    public boolean hasESPE() {
        return espe;
    }

    public double espe() {
        return espe ? fromFixed(join(get(espeIndex()), get(espeIndex() + 1))) : 0D;
    }

    public double maxESPE() {
        return espe ? fromFixed(join(get(espeIndex() + 2), get(espeIndex() + 3))) : 0D;
    }

    // 客户端收到的是有符号 short
    public int extra(int i) {
        return (short) get(BASE_COUNT + i);
    }

    public int extraWide(int i) {
        return join(get(BASE_COUNT + i), get(BASE_COUNT + i + 1));
    }

    public double extraFixed(int i) {
        return fromFixed(extraWide(i));
    }

    private int espeIndex() {
        return BASE_COUNT + extraCount;
    }

    private static int toFixed(double value) {
        if (!(value > 0)) {
            return 0;
        }
        double scaled = value * FIXED_SCALE;
        return scaled >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) Math.round(scaled);
    }

    private static double fromFixed(int fixed) {
        // 定点值总是非负；按无符号读，防止哪天夹到上限以上时变成负数
        return Integer.toUnsignedLong(fixed) / FIXED_SCALE;
    }

    private static int low(int value) {
        return value & 0xFFFF;
    }

    private static int high(int value) {
        return (value >>> 16) & 0xFFFF;
    }

    private static int join(int low, int high) {
        return (low & 0xFFFF) | ((high & 0xFFFF) << 16);
    }
}
