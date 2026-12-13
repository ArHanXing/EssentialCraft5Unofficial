package com.flameforge.essentialcraft5.worldgen.hoanna.vault;

import com.flameforge.essentialcraft5.registry.ECHoannaStructures;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.neoforge.registries.DeferredHolder;

// 注册名上线后不能改：结构类型写在数据包里，拼件类型写进区块存档的结构起点；拼件 NBT 的字段只能加、不能改含义。
// 名字照 ECHoannaStructures.PLANNED_*；由 ECHoannaStructures.init() 调 init()，赶在 RegisterEvent 之前登记。
public final class VaultStructures {

    public static final DeferredHolder<StructureType<?>, StructureType<SealedVaultStructure>> SEALED_VAULT =
            ECHoannaStructures.structureType("sealed_vault", SealedVaultStructure.CODEC);

    public static final DeferredHolder<StructurePieceType, StructurePieceType> VAULT_STELE = ECHoannaStructures.contextlessPiece("vault_stele", VaultPieces.Stele::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> VAULT_SHAFT = ECHoannaStructures.contextlessPiece("vault_shaft", VaultPieces.Shaft::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> VAULT_ANTECHAMBER = ECHoannaStructures.contextlessPiece("vault_antechamber", VaultPieces.Antechamber::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> VAULT_CHAMBER = ECHoannaStructures.contextlessPiece("vault_chamber", VaultPieces.Chamber::new);

    private VaultStructures() {
    }

    // 空方法，只为触发本类加载、登记静态字段
    public static void init() {
    }
}
