package com.flameforge.essentialcraft5.worldgen.hoanna.sunken;

import com.flameforge.essentialcraft5.registry.ECHoannaStructures;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.neoforge.registries.DeferredHolder;

// 由 ECHoannaStructures.init() 调 init()，本类加载时静态字段登记，要赶在 RegisterEvent 之前。
// 注册名上线后不能改：结构类型写在数据包 JSON 里，拼件类型写进区块存档的结构起点，改了旧存档的区块读不回来。
public final class SunkenStructures {

    public static final DeferredHolder<StructureType<?>, StructureType<SunkenDistrictStructure>> SUNKEN_DISTRICT =
            ECHoannaStructures.structureType("sunken_district", SunkenDistrictStructure.CODEC);

    public static final DeferredHolder<StructurePieceType, StructurePieceType> SUNKEN_DOME = ECHoannaStructures.contextlessPiece("sunken_dome", SunkenPieces.Dome::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> SUNKEN_HOUSE = ECHoannaStructures.contextlessPiece("sunken_house", SunkenPieces.House::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> SUNKEN_TOWER = ECHoannaStructures.contextlessPiece("sunken_tower", SunkenPieces.Tower::new);

    private SunkenStructures() {
    }

    /** 调用它只是为了触发本类加载（静态字段登记） */
    public static void init() {
    }
}
