package com.flameforge.essentialcraft5.worldgen.hoanna.town;

import com.flameforge.essentialcraft5.registry.ECHoannaStructures;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.neoforge.registries.DeferredHolder;

// 注册名上线后不能改：结构类型写在数据包里，拼件类型写进区块存档的结构起点。
// 原作 1.12 的拼件名（ToStart、ToHouse1~4……）不用兼容，1.20.1 读不了 1.12 的结构数据。
public final class TownStructures {

    public static final DeferredHolder<StructureType<?>, StructureType<HoannaTownStructure>> HOANNA_TOWN =
            ECHoannaStructures.structureType("hoanna_town", HoannaTownStructure.CODEC);

    public static final DeferredHolder<StructurePieceType, StructurePieceType> TOWN_START = ECHoannaStructures.contextlessPiece("town_start", HoannaTownPieces.Start::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> TOWN_ROAD = ECHoannaStructures.contextlessPiece("town_road", HoannaTownPieces.Road::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> TOWN_TOWER = ECHoannaStructures.contextlessPiece("town_tower", HoannaTownPieces.Tower::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> TOWN_HOUSE = ECHoannaStructures.contextlessPiece("town_house", HoannaTownPieces.House::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> TOWN_SPREADER =
            ECHoannaStructures.contextlessPiece("town_spreader", HoannaTownPieces.Spreader::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> TOWN_TORCH = ECHoannaStructures.contextlessPiece("town_torch", HoannaTownPieces.Torch::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> TOWN_CRATER = ECHoannaStructures.contextlessPiece("town_crater", HoannaTownPieces.Crater::new);

    private TownStructures() {
    }

    // 空方法，只为触发本类加载、登记静态字段，赶在 RegisterEvent 之前
    public static void init() {
    }
}
