package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

// 没有条目 = 还没醒：更新前生成的城镇也是这样，第一次有人走近时醒，不用给城镇拼件加字段
// 真进了世界才记 SPAWNED，生成被取消的保持没有条目；和平难度散去时删条目，难度调回来有人走近再醒
// 一座城一条，最多几千条，不清理；城镇只在海纳尔，只有那个世界的线程来改
public final class TownGuardians extends SavedData {

    public static final String NAME = "essentialcraft5_town_guardians";

    private static final String TAG_TOWNS = "towns";
    private static final String TAG_DIMENSION = "dimension";
    private static final String TAG_CHUNK = "chunk";
    private static final String TAG_STATE = "state";

    public enum State {
        SPAWNED,
        DEFEATED,
        ABANDONED;

        @Nullable
        static State byName(String name) {
            for (State state : values()) {
                if (state.name().equalsIgnoreCase(name)) {
                    return state;
                }
            }
            return null;
        }
    }

    public record Town(ResourceKey<Level> dimension, long startChunk) {

        public ChunkPos chunk() {
            return new ChunkPos(startChunk);
        }
    }

    private final Map<Town, State> towns = new LinkedHashMap<>();

    private record Cached(MinecraftServer server, TownGuardians data) {
    }

    // 主世界的存档表不能从别的世界的 tick 里现取，开服时先取好
    @Nullable
    private static volatile Cached cached;

    public TownGuardians() {
    }

    public static TownGuardians get(MinecraftServer server) {
        Cached known = cached;
        if (known != null && known.server == server) {
            return known.data;
        }
        TownGuardians data = server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(TownGuardians::new, (tag, registries) -> load(tag)), NAME);
        cached = new Cached(server, data);
        return data;
    }

    @Nullable
    public State state(Town town) {
        return towns.get(town);
    }

    public void set(Town town, State state) {
        if (towns.put(town, state) != state) {
            setDirty();
        }
    }

    public void clear(Town town) {
        if (towns.remove(town) != null) {
            setDirty();
        }
    }

    public int size() {
        return towns.size();
    }

    public static TownGuardians load(CompoundTag tag) {
        TownGuardians data = new TownGuardians();
        for (Tag entry : tag.getList(TAG_TOWNS, Tag.TAG_COMPOUND)) {
            CompoundTag row = (CompoundTag) entry;
            ResourceLocation dimension = ResourceLocation.tryParse(row.getString(TAG_DIMENSION));
            State state = State.byName(row.getString(TAG_STATE));
            if (dimension == null || state == null || !row.contains(TAG_CHUNK, Tag.TAG_LONG)) {
                continue;
            }
            data.towns.put(new Town(ResourceKey.create(Registries.DIMENSION, dimension), row.getLong(TAG_CHUNK)), state);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<Town, State> entry : towns.entrySet()) {
            CompoundTag row = new CompoundTag();
            row.putString(TAG_DIMENSION, entry.getKey().dimension().location().toString());
            row.putLong(TAG_CHUNK, entry.getKey().startChunk());
            row.putString(TAG_STATE, entry.getValue().name().toLowerCase(java.util.Locale.ROOT));
            list.add(row);
        }
        tag.put(TAG_TOWNS, list);
        return tag;
    }

    // 类名带模块前缀：同一个包里事件类撞名时只会调到其中一个
    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class TownGuardianDataEvents {

        private TownGuardianDataEvents() {
        }

        @SubscribeEvent
        public static void townGuardiansServerStarted(ServerStartedEvent event) {
            get(event.getServer());
        }

        @SubscribeEvent
        public static void townGuardiansServerStopped(ServerStoppedEvent event) {
            cached = null;
        }
    }
}
