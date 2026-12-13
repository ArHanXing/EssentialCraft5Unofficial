package com.flameforge.essentialcraft5.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

// 充放电每刻都在改它，放在 custom_data 里每改一次要整份复制（一万次充放：只有这三个键时是原来的 7 倍，带同调和模块数据时一百多倍）。
// 1.20.1 存档里这三个键在物品 NBT 顶层，升级后落在 custom_data 里：读时没有组件就去那里找，第一次写时挪过来。
public record ItemMRU(int mru, float balance, boolean storage) {

    public static final String LEGACY_MRU = "mru";
    public static final String LEGACY_BALANCE = "balance";
    public static final String LEGACY_STORAGE = "storage";

    /** 和 MRUBalance.PURE 一样；不引用它是为了让这个包不依赖 mru 包 */
    public static final float PURE = 1F;

    public static final ItemMRU EMPTY = new ItemMRU(0, PURE, false);

    public static final Codec<ItemMRU> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("mru", 0).forGetter(ItemMRU::mru),
            Codec.FLOAT.optionalFieldOf("balance", PURE).forGetter(ItemMRU::balance),
            Codec.BOOL.optionalFieldOf("storage", false).forGetter(ItemMRU::storage)
    ).apply(i, ItemMRU::new));

    public static final StreamCodec<ByteBuf, ItemMRU> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ItemMRU::mru,
            ByteBufCodecs.FLOAT, ItemMRU::balance,
            ByteBufCodecs.BOOL, ItemMRU::storage,
            ItemMRU::new);

    public ItemMRU withMRU(int value) {
        return new ItemMRU(value, balance, storage);
    }

    public ItemMRU withBalance(float value) {
        return new ItemMRU(mru, value, storage);
    }

    public ItemMRU withStorage(boolean value) {
        return new ItemMRU(mru, balance, value);
    }

    // 数值不夹，夹到上限由调用方做
    public static ItemMRU get(ItemStack stack) {
        ItemMRU value = stack.get(ECDataComponents.ITEM_MRU.get());
        if (value != null) {
            return value;
        }
        CompoundTag legacy = StackData.peekOrNull(stack);
        if (legacy == null || !hasLegacy(legacy)) {
            return EMPTY;
        }
        return new ItemMRU(legacy.getInt(LEGACY_MRU),
                legacy.contains(LEGACY_BALANCE) ? legacy.getFloat(LEGACY_BALANCE) : PURE,
                legacy.getBoolean(LEGACY_STORAGE));
    }

    public static void set(ItemStack stack, ItemMRU value) {
        stack.set(ECDataComponents.ITEM_MRU.get(), value);
        CompoundTag legacy = StackData.peekOrNull(stack);
        if (legacy != null && hasLegacy(legacy)) {
            StackData.remove(stack, LEGACY_MRU, LEGACY_BALANCE, LEGACY_STORAGE);
        }
    }

    private static boolean hasLegacy(CompoundTag tag) {
        return tag.contains(LEGACY_MRU) || tag.contains(LEGACY_BALANCE) || tag.contains(LEGACY_STORAGE);
    }
}
