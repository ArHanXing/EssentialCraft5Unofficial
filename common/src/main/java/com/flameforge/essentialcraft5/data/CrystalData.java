package com.flameforge.essentialcraft5.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

// 字段名和 1.20.1 BlockEntityTag 里的键一致（size、fire、water、earth、air），旧档迁移时整块原样挪进来，缺的按 0。
public record CrystalData(double size, double fire, double water, double earth, double air) {

    public static final CrystalData EMPTY = new CrystalData(0D, 0D, 0D, 0D, 0D);

    public static final Codec<CrystalData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.DOUBLE.optionalFieldOf("size", 0D).forGetter(CrystalData::size),
            Codec.DOUBLE.optionalFieldOf("fire", 0D).forGetter(CrystalData::fire),
            Codec.DOUBLE.optionalFieldOf("water", 0D).forGetter(CrystalData::water),
            Codec.DOUBLE.optionalFieldOf("earth", 0D).forGetter(CrystalData::earth),
            Codec.DOUBLE.optionalFieldOf("air", 0D).forGetter(CrystalData::air)
    ).apply(i, CrystalData::new));

    public static final StreamCodec<ByteBuf, CrystalData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, CrystalData::size,
            ByteBufCodecs.DOUBLE, CrystalData::fire,
            ByteBufCodecs.DOUBLE, CrystalData::water,
            ByteBufCodecs.DOUBLE, CrystalData::earth,
            ByteBufCodecs.DOUBLE, CrystalData::air,
            CrystalData::new);
}
