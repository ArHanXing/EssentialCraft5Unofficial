package com.flameforge.essentialcraft5.util;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Abilities;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

// 按来源记账，取最快的速度，最后一个来源撤掉才收回；第一次给时本来就能飞的，收回时不关 mayfly，只还原速度。创造 / 旁观不碰。
// 只在状态变化时写能力、发同步包，不每刻覆盖：插件、别的模组中途关掉飞行，这里不抢回来。压制器每刻都调，要写得便宜。
// 重登时来源先标成待确认，给飞行的模块至少每 20 刻重新 grant 一次，宽限期内照旧能飞，免得半空下线、上线就掉下去。
// 原版登录、生存和冒险互切会清掉 mayfly / flying，在 LoadFromFile 里记下重新给上；纯 Forge 跨维度 teleportTo 不补发能力包，换维度时补发。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class ECFlight {

    public static final String TAG = "essentialcraft5:flight";
    // 按新玩家对象的 tickCount 算
    public static final int RELOGIN_GRACE_TICKS = 60;
    // 原版 Abilities.flyingSpeed 的初值
    public static final float VANILLA_FLY_SPEED = 0.05F;

    private static final String SOURCES = "sources";
    private static final String STALE = "stale";
    private static final String APPLIED = "applied";
    private static final String OTHERS = "others";
    private static final String BASE_SPEED = "base_speed";
    private static final String SET_SPEED = "set_speed";
    // 生存和冒险互切后原版会清掉 mayfly，按它认出来重新给上
    private static final String MODE = "mode";
    /** 读档时记下：原版登录流程马上要清掉 mayfly / flying，下一次 update 重新给上 */
    private static final String REASSERT = "reassert";
    // 半空下线的，上线照样在飞
    private static final String REASSERT_FLYING = "reassert_flying";

    private static final List<Predicate<ServerPlayer>> SUPPRESSORS = new CopyOnWriteArrayList<>();

    private ECFlight() {
    }

    public static void grant(ServerPlayer player, ResourceLocation source, float flySpeed) {
        Objects.requireNonNull(source);
        CompoundTag data = data(player, true);
        CompoundTag sources = data.getCompound(SOURCES);
        sources.putFloat(source.toString(), Math.max(0F, flySpeed));
        data.put(SOURCES, sources);
        CompoundTag stale = data.getCompound(STALE);
        if (stale.contains(source.toString())) {
            stale.remove(source.toString());
            data.put(STALE, stale);
        }
        update(player);
    }

    public static void revoke(ServerPlayer player, ResourceLocation source) {
        CompoundTag data = data(player, false);
        if (data == null) {
            return;
        }
        CompoundTag sources = data.getCompound(SOURCES);
        if (!sources.contains(source.toString())) {
            return;
        }
        sources.remove(source.toString());
        data.put(SOURCES, sources);
        CompoundTag stale = data.getCompound(STALE);
        stale.remove(source.toString());
        data.put(STALE, stale);
        update(player);
    }

    // 模组构造阶段登记一次
    public static void registerSuppressor(Predicate<ServerPlayer> suppressed) {
        SUPPRESSORS.add(Objects.requireNonNull(suppressed));
    }

    public static void unregisterSuppressor(Predicate<ServerPlayer> suppressed) {
        SUPPRESSORS.remove(suppressed);
    }

    public static boolean isGranted(ServerPlayer player, ResourceLocation source) {
        CompoundTag data = data(player, false);
        return data != null && data.getCompound(SOURCES).contains(source.toString());
    }

    public static boolean isApplied(ServerPlayer player) {
        CompoundTag data = data(player, false);
        return data != null && data.getBoolean(APPLIED);
    }

    public static boolean isSuppressed(ServerPlayer player) {
        for (Predicate<ServerPlayer> suppressor : SUPPRESSORS) {
            if (suppressor.test(player)) {
                return true;
            }
        }
        return false;
    }

    public static void update(ServerPlayer player) {
        CompoundTag data = data(player, false);
        if (data == null) {
            return;
        }
        CompoundTag sources = data.getCompound(SOURCES);
        CompoundTag stale = data.getCompound(STALE);
        if (!stale.isEmpty() && player.tickCount > RELOGIN_GRACE_TICKS) {
            for (String key : stale.getAllKeys()) {
                sources.remove(key);
            }
            data.put(SOURCES, sources);
            data.remove(STALE);
        }
        boolean applied = data.getBoolean(APPLIED);
        Abilities abilities = player.getAbilities();
        boolean vanillaManaged = player.isCreative() || player.isSpectator();
        boolean want = !sources.isEmpty() && !vanillaManaged && !isSuppressed(player);
        boolean changed = false;
        if (want) {
            float speed = speedOf(sources);
            int mode = player.gameMode.getGameModeForPlayer().getId();
            if (!applied) {
                data.putBoolean(OTHERS, abilities.mayfly);
                data.putFloat(BASE_SPEED, abilities.getFlyingSpeed());
                abilities.mayfly = true;
                abilities.setFlyingSpeed(speed);
                data.putFloat(SET_SPEED, speed);
                data.putInt(MODE, mode);
                data.putBoolean(APPLIED, true);
                changed = true;
            } else {
                // 原版登录、生存 ↔ 冒险互切清掉了 mayfly（见类注释）：重新给上。APPLIED / OTHERS / 速度都不动——
                // 置回未接管会让上面的分支把本模组自己设的速度记成 BASE_SPEED。老存档的记账没有 MODE（读出 0 = 生存），冒险玩家多给一次，无害
                boolean relogin = data.getBoolean(REASSERT);
                if (relogin || data.getInt(MODE) != mode) {
                    abilities.mayfly = true;
                    if (relogin) {
                        abilities.flying = data.getBoolean(REASSERT_FLYING);
                    }
                    data.putInt(MODE, mode);
                    changed = true;
                }
                if (data.getFloat(SET_SPEED) != speed) {
                    if (abilities.getFlyingSpeed() == data.getFloat(SET_SPEED)) {
                        abilities.setFlyingSpeed(speed);
                        changed = true;
                    }
                    data.putFloat(SET_SPEED, speed);
                }
            }
        } else if (applied) {
            if (!vanillaManaged && !data.getBoolean(OTHERS)) {
                abilities.mayfly = false;
                abilities.flying = false;
            }
            if (abilities.getFlyingSpeed() == data.getFloat(SET_SPEED)) {
                abilities.setFlyingSpeed(data.contains(BASE_SPEED) ? data.getFloat(BASE_SPEED) : VANILLA_FLY_SPEED);
            }
            data.putBoolean(APPLIED, false);
            changed = true;
        }
        // 读档时记下的只管登录后的第一次 update：没在给（创造 / 旁观 / 被压制 / 没有来源）就作废
        data.remove(REASSERT);
        data.remove(REASSERT_FLYING);
        if (sources.isEmpty() && !data.getBoolean(APPLIED)) {
            player.getPersistentData().remove(TAG);
        }
        if (changed) {
            player.onUpdateAbilities();
        }
    }

    private static float speedOf(CompoundTag sources) {
        float speed = 0F;
        for (String key : sources.getAllKeys()) {
            speed = Math.max(speed, sources.getFloat(key));
        }
        return speed;
    }

    private static CompoundTag data(ServerPlayer player, boolean create) {
        CompoundTag root = player.getPersistentData();
        if (root.contains(TAG, Tag.TAG_COMPOUND)) {
            return root.getCompound(TAG);
        }
        if (!create) {
            return null;
        }
        CompoundTag data = new CompoundTag();
        root.put(TAG, data);
        return data;
    }

    @SubscribeEvent
    public static void onFlightPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || !player.getPersistentData().contains(TAG, Tag.TAG_COMPOUND)) {
            return;
        }
        update(player);
    }

    // 两条读档路径都在 player.load 之后、原版 loadGameTypes 之前发，这时能力还是存档里的
    @SubscribeEvent
    public static void onFlightLoadFromFile(PlayerEvent.LoadFromFile event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            onLoadedFromSave(player);
        }
    }

    public static void onLoadedFromSave(ServerPlayer player) {
        CompoundTag data = data(player, false);
        if (data == null || !data.getBoolean(APPLIED)) {
            return;
        }
        data.putBoolean(REASSERT, true);
        data.putBoolean(REASSERT_FLYING, player.getAbilities().flying);
    }

    @SubscribeEvent
    public static void onFlightLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            loggedIn(player);
        }
    }

    public static void loggedIn(ServerPlayer player) {
        markStale(player);
        update(player);
    }

    // 纯 Forge 上跨维度的 teleportTo 不补发能力包，客户端换了新的本地玩家，能力是默认的
    @SubscribeEvent
    public static void onFlightChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            resync(player);
        }
    }

    public static void resync(ServerPlayer player) {
        if (isApplied(player)) {
            player.onUpdateAbilities();
        }
    }

    public static void markStale(ServerPlayer player) {
        CompoundTag data = data(player, false);
        if (data == null) {
            return;
        }
        CompoundTag stale = new CompoundTag();
        for (String key : data.getCompound(SOURCES).getAllKeys()) {
            stale.putBoolean(key, true);
        }
        data.put(STALE, stale);
    }
}
