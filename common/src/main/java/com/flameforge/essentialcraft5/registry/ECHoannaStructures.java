package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.worldgen.hoanna.outpost.OutpostStructures;
import com.flameforge.essentialcraft5.worldgen.hoanna.sunken.SunkenStructures;
import com.flameforge.essentialcraft5.worldgen.hoanna.town.TownStructures;
import com.flameforge.essentialcraft5.worldgen.hoanna.underground.UndergroundStructures;
import com.flameforge.essentialcraft5.worldgen.hoanna.vault.VaultStructures;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// ECRegistries 没有 STRUCTURE_TYPE / STRUCTURE_PIECE 的 DeferredRegister，所以自己登记、在 RegisterEvent 里注册；
// 登记必须在 RegisterEvent 之前（模组构造期、init() 链上），晚了抛异常。
// 结构类型 id 在结构 JSON 的 type 里，拼件类型 id 写进区块存档，上线后都不能改名，改了旧存档的区块读不回来。
// 结构 JSON 由注册类型的模块自己带：引用的类型没注册时数据包加载失败、服务器起不来。
@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class ECHoannaStructures {

    // GameTest 核对注册的都在表里；发布以后这些名字和拼件名都不能改
    public static final Set<String> PLANNED_STRUCTURE_TYPES = Set.of("hoanna_town", "old_catacombs", "modern_shafts",
            "sealed_vault", "sunken_district", "inquisitorium_outpost");
    public static final Set<String> PLANNED_TOWN_PIECES = Set.of("town_start", "town_road", "town_tower", "town_house", "town_spreader", "town_torch",
            "town_crater");
    public static final Set<String> PLANNED_UNDERGROUND_PIECES = Set.of("catacomb_room", "catacomb_corridor", "catacomb_exit",
            "shaft_room", "shaft_corridor", "shaft_crossing", "shaft_stairs");
    public static final Set<String> PLANNED_VAULT_PIECES = Set.of("vault_stele", "vault_shaft", "vault_antechamber", "vault_chamber");
    public static final Set<String> PLANNED_SUNKEN_PIECES = Set.of("sunken_dome", "sunken_house", "sunken_tower");
    public static final Set<String> PLANNED_OUTPOST_PIECES = Set.of("outpost_arena", "outpost_pylon", "outpost_dais", "outpost_camp");
    public static final Set<String> PLANNED_PIECE_TYPES = union(PLANNED_TOWN_PIECES, PLANNED_UNDERGROUND_PIECES, PLANNED_VAULT_PIECES,
            PLANNED_SUNKEN_PIECES, PLANNED_OUTPOST_PIECES);

    private static final Map<ResourceLocation, StructureType<?>> STRUCTURE_TYPES = new LinkedHashMap<>();
    private static final Map<ResourceLocation, StructurePieceType> PIECE_TYPES = new LinkedHashMap<>();
    private static boolean structureTypesRegistered;
    private static boolean pieceTypesRegistered;

    private ECHoannaStructures() {
    }

    public static void init() {
        TownStructures.init();
        UndergroundStructures.init();
        VaultStructures.init();
        SunkenStructures.init();
        OutpostStructures.init();
    }

    public static synchronized <S extends Structure> DeferredHolder<StructureType<?>, StructureType<S>> structureType(String name, MapCodec<S> codec) {
        if (structureTypesRegistered) {
            throw new IllegalStateException("海纳尔结构类型 " + name + " 登记得太晚：RegisterEvent 已经发过了（要在模组构造期、init() 链上登记）");
        }
        ResourceLocation id = EssentialCraft5.id(name);
        StructureType<S> type = () -> codec;
        if (STRUCTURE_TYPES.putIfAbsent(id, type) != null) {
            throw new IllegalStateException("海纳尔结构类型重名：" + id);
        }
        return DeferredHolder.create(Registries.STRUCTURE_TYPE, id);
    }

    // 只要 CompoundTag 的用 contextlessPiece；两个方法不重名，免得构造器引用在重载之间有歧义
    public static synchronized DeferredHolder<StructurePieceType, StructurePieceType> pieceType(String name, StructurePieceType type) {
        if (pieceTypesRegistered) {
            throw new IllegalStateException("海纳尔拼件类型 " + name + " 登记得太晚：RegisterEvent 已经发过了（要在模组构造期、init() 链上登记）");
        }
        ResourceLocation id = EssentialCraft5.id(name);
        if (PIECE_TYPES.putIfAbsent(id, type) != null) {
            throw new IllegalStateException("海纳尔拼件类型重名：" + id);
        }
        return DeferredHolder.create(Registries.STRUCTURE_PIECE, id);
    }

    public static DeferredHolder<StructurePieceType, StructurePieceType> contextlessPiece(String name, StructurePieceType.ContextlessType type) {
        return pieceType(name, type);
    }

    public static synchronized List<ResourceLocation> structureTypeIds() {
        return List.copyOf(STRUCTURE_TYPES.keySet());
    }

    public static synchronized List<ResourceLocation> pieceTypeIds() {
        return List.copyOf(PIECE_TYPES.keySet());
    }

    @SubscribeEvent
    public static void registerHoannaStructures(RegisterEvent event) {
        event.register(Registries.STRUCTURE_TYPE, helper -> {
            synchronized (ECHoannaStructures.class) {
                structureTypesRegistered = true;
                STRUCTURE_TYPES.forEach(helper::register);
            }
        });
        event.register(Registries.STRUCTURE_PIECE, helper -> {
            synchronized (ECHoannaStructures.class) {
                pieceTypesRegistered = true;
                PIECE_TYPES.forEach(helper::register);
            }
        });
    }

    @SafeVarargs
    private static Set<String> union(Set<String>... sets) {
        Set<String> all = new java.util.LinkedHashSet<>();
        for (Set<String> set : sets) {
            all.addAll(set);
        }
        return Collections.unmodifiableSet(all);
    }
}
