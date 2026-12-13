package com.flameforge.essentialcraft5.worldgen.hoanna.outpost;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECHoannaStructures;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.neoforge.registries.DeferredHolder;

// 由 ECHoannaStructures.init() 调 init()，本类加载时静态字段登记，要赶在 RegisterEvent 之前。
// 注册名上线后不能改：结构类型写在数据包 JSON 里，拼件类型写进区块存档的结构起点，改了旧存档的区块读不回来。
public final class OutpostStructures {

    public static final DeferredHolder<StructureType<?>, StructureType<InquisitoriumOutpostStructure>> INQUISITORIUM_OUTPOST =
            ECHoannaStructures.structureType("inquisitorium_outpost", InquisitoriumOutpostStructure.CODEC);

    public static final DeferredHolder<StructurePieceType, StructurePieceType> OUTPOST_ARENA = ECHoannaStructures.contextlessPiece("outpost_arena", OutpostPieces.Arena::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> OUTPOST_PYLON = ECHoannaStructures.contextlessPiece("outpost_pylon", OutpostPieces.Pylon::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> OUTPOST_DAIS = ECHoannaStructures.contextlessPiece("outpost_dais", OutpostPieces.Dais::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> OUTPOST_CAMP = ECHoannaStructures.contextlessPiece("outpost_camp", OutpostPieces.Camp::new);

    public static final ResourceKey<Structure> STRUCTURE = ResourceKey.create(Registries.STRUCTURE, EssentialCraft5.id("inquisitorium_outpost"));
    public static final ResourceKey<StructureSet> SET = ResourceKey.create(Registries.STRUCTURE_SET, EssentialCraft5.id("inquisitorium_outpost"));
    /** 结构集 JSON 里的 salt（上线后不能改：改了所有前哨都挪位置）；JSON 和它一致由 GameTest 守着 */
    public static final int SALT = 202610267;

    private OutpostStructures() {
    }

    /** 调用它只是为了触发本类加载（静态字段登记） */
    public static void init() {
    }
}
