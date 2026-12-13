package com.flameforge.essentialcraft5.util;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Locale;

// 每只 Mob 在 FinalizeSpawn 里记一次来源，存在持久数据里；记过的不再改，别的模组再调一次 finalizeSpawn 也洗不白刷怪笼来的。
// 转化、僵尸增援、史莱姆分裂沿用原来那只的来源，不然刷怪笼的怪换个身份就洗白了；分裂不经 finalizeSpawn，在子体进世界时找附近已死的母体。
// 没记过的读成 UNKNOWN：只排除人为来源的读法当它不是刷怪笼来的，公平击杀反过来一律不认；增援、转化来的也不公平。
// 本模组自己放的生物要么走 EventHooks.onFinalizeSpawn（直接调 mob.finalizeSpawn 不发事件），要么放进世界前先 set。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class SpawnOrigin {

    public static final String KEY = EssentialCraft5.MODID + ":origin";
    // 排查用，判定只看 KEY
    public static final String KEY_TYPE = EssentialCraft5.MODID + ":origin_type";
    // 来源照抄原来那只，但不再算公平
    public static final String KEY_CONVERTED = EssentialCraft5.MODID + ":origin_converted";

    /**
     * 来源。存档里存小写名（{@link #id}），<b>只能往后加、不能改名</b>：改了名的旧存档读出来是「未知」。
     */
    public enum Origin {
        SPAWNER,
        SPAWN_EGG,
        NATURAL,
        STRUCTURE,
        SUMMONED,
        OTHER,
        UNKNOWN,
        // 原版 EVENT 生成类型，以及本模组事件刷的怪
        EVENT,
        // 巢穴代码用 SpawnOrigin.set 标上
        NEST,
        // 召唤代码用 SpawnOrigin.set 标上；首领战里被首领叫出来的小怪照旧是 SUMMONED
        BOSS;

        private final String id = name().toLowerCase(Locale.ROOT);

        public String id() {
            return id;
        }

        // 防刷怪塔的几处都只排除这两种
        public boolean isArtificial() {
            return this == SPAWNER || this == SPAWN_EGG;
        }

        // 增援、转化另判，见 SpawnOrigin.isFair
        public boolean isFair() {
            return this == NATURAL || this == EVENT || this == STRUCTURE || this == NEST || this == BOSS;
        }

        static Origin byId(String id) {
            for (Origin origin : values()) {
                if (origin != UNKNOWN && origin.id.equals(id)) {
                    return origin;
                }
            }
            return UNKNOWN;
        }
    }

    // 增援在同一次 hurt 里、同一条线程上同步生成，所以按线程记
    private static final ThreadLocal<Aid> AID = new ThreadLocal<>();

    private record Aid(WeakReference<Mob> summoner, ResourceKey<Level> level, long tick) {
    }

    private SpawnOrigin() {
    }

    public static Origin of(@Nullable Entity entity) {
        if (entity == null) {
            return Origin.UNKNOWN;
        }
        CompoundTag data = entity.getPersistentData();
        return data.contains(KEY, Tag.TAG_STRING) ? Origin.byId(data.getString(KEY)) : Origin.UNKNOWN;
    }

    public static boolean isArtificial(@Nullable Entity entity) {
        return of(entity).isArtificial();
    }

    // 增援（原始类型 REINFORCEMENT）、转化出来的不算；没记过的不公平
    public static boolean isFair(@Nullable Entity entity) {
        if (entity == null || !of(entity).isFair()) {
            return false;
        }
        CompoundTag data = entity.getPersistentData();
        return !data.getBoolean(KEY_CONVERTED) && !MobSpawnType.REINFORCEMENT.name().equals(data.getString(KEY_TYPE));
    }

    public static void set(Entity entity, Origin origin) {
        set(entity, origin, null);
    }

    private static void set(Entity entity, Origin origin, @Nullable String rawType) {
        CompoundTag data = entity.getPersistentData();
        data.remove(KEY_CONVERTED);
        if (origin == Origin.UNKNOWN) {
            data.remove(KEY);
            data.remove(KEY_TYPE);
            return;
        }
        data.putString(KEY, origin.id());
        if (rawType != null) {
            data.putString(KEY_TYPE, rawType);
        } else {
            data.remove(KEY_TYPE);
        }
    }

    public static Origin classify(@Nullable MobSpawnType type, boolean fromSpawnerBlock) {
        if (fromSpawnerBlock) {
            return Origin.SPAWNER;
        }
        if (type == null) {
            return Origin.OTHER;
        }
        return switch (type) {
            case SPAWNER, TRIGGERED -> Origin.SPAWNER;
            case SPAWN_EGG, DISPENSER -> Origin.SPAWN_EGG;
            case NATURAL, CHUNK_GENERATION, PATROL -> Origin.NATURAL;
            case EVENT -> Origin.EVENT;
            case STRUCTURE -> Origin.STRUCTURE;
            case MOB_SUMMONED, REINFORCEMENT, JOCKEY -> Origin.SUMMONED;
            default -> Origin.OTHER;
        };
    }

    // LOWEST、收被取消的：别的模组取消了 finalizeSpawn 时生物照样生成，只是不跑初始化，也要记
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        Mob mob = event.getEntity();
        if (mob.getPersistentData().contains(KEY, Tag.TAG_STRING)) {
            return;
        }
        MobSpawnType type = event.getSpawnType();
        if (type == MobSpawnType.REINFORCEMENT) {
            Mob summoner = takeAidSummoner(mob);
            if (summoner != null && summoner.getPersistentData().contains(KEY, Tag.TAG_STRING)) {
                set(mob, of(summoner), type.name());
                return;
            }
        }
        set(mob, classify(type, event.getSpawner() != null), type == null ? null : type.name());
    }

    /**
     * 两处都记：攻击阶段被后面的受伤监听取消时伤害阶段不发；伤害阶段那次能把中途挨打的别的僵尸覆盖回来。
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAidCallerIncoming(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Zombie zombie) {
            noteAidCaller(zombie);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAidCallerDamaged(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof Zombie zombie) {
            noteAidCaller(zombie);
        }
    }

    public static void noteAidCaller(Mob summoner) {
        if (summoner.level().isClientSide) {
            return;
        }
        AID.set(new Aid(new WeakReference<>(summoner), summoner.level().dimension(), tick(summoner)));
    }

    @Nullable
    private static Mob takeAidSummoner(Mob reinforcement) {
        Aid aid = AID.get();
        if (aid == null) {
            return null;
        }
        AID.remove();
        Mob summoner = aid.summoner().get();
        if (summoner == null || summoner == reinforcement || aid.level() != reinforcement.level().dimension()
                || aid.tick() != tick(reinforcement)) {
            return null;
        }
        // 原版把增援撒在召唤者每轴 7～40 格处；隔得更远的是别处叫来的，记着的那只只是同一刻挨过打
        if (Math.abs(summoner.getX() - reinforcement.getX()) > 41D || Math.abs(summoner.getY() - reinforcement.getY()) > 41D
                || Math.abs(summoner.getZ() - reinforcement.getZ()) > 41D) {
            return null;
        }
        return summoner;
    }

    private static long tick(Entity entity) {
        MinecraftServer server = entity.getServer();
        return server != null ? server.getTickCount() : entity.level().getGameTime();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSlimeSplitJoin(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof Slime child) || event.loadedFromDisk() || event.getLevel().isClientSide()
                || child.getPersistentData().contains(KEY, Tag.TAG_STRING)) {
            return;
        }
        Slime parent = splitParent(child);
        if (parent != null) {
            copy(parent, child);
        }
    }

    // 母体把子体撒在水平 ±个子 / 8 格以内、高 0.5 格处，按这个范围找
    @Nullable
    public static Slime splitParent(Slime child) {
        double reach = Math.max(1.5D, (child.getSize() * 2 + 1) / 8D + 0.5D);
        AABB box = new AABB(child.getX() - reach, child.getY() - 1.5D, child.getZ() - reach,
                child.getX() + reach, child.getY() + 1D, child.getZ() + reach);
        List<Slime> found = child.level().getEntitiesOfClass(Slime.class, box, other -> other != child && other.getType() == child.getType()
                && other.isDeadOrDying() && other.getSize() > child.getSize() && other.getPersistentData().contains(KEY, Tag.TAG_STRING));
        Slime best = null;
        for (Slime other : found) {
            if (best == null || other.distanceToSqr(child) < best.distanceToSqr(child)) {
                best = other;
            }
        }
        return best;
    }

    // 不然刷怪笼的僵尸泡水变溺尸就洗白了；另记转化标记，公平击杀不认
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onConversion(LivingConversionEvent.Post event) {
        Entity outcome = event.getOutcome();
        if (outcome != null) {
            copy(event.getEntity(), outcome);
            outcome.getPersistentData().putBoolean(KEY_CONVERTED, true);
        }
    }

    private static void copy(Entity from, Entity to) {
        CompoundTag source = from.getPersistentData();
        if (!source.contains(KEY, Tag.TAG_STRING)) {
            return;
        }
        CompoundTag target = to.getPersistentData();
        target.putString(KEY, source.getString(KEY));
        if (source.contains(KEY_TYPE, Tag.TAG_STRING)) {
            target.putString(KEY_TYPE, source.getString(KEY_TYPE));
        } else {
            target.remove(KEY_TYPE);
        }
        if (source.getBoolean(KEY_CONVERTED)) {
            target.putBoolean(KEY_CONVERTED, true);
        }
    }

    @SubscribeEvent
    public static void onSpawnOriginServerStopped(ServerStoppedEvent event) {
        AID.remove();
    }
}
