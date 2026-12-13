package com.flameforge.essentialcraft5.compat.curio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// 只用 java.* 类型：插件在目标类变换的当口写这里，顺带加载游戏类可能让它们在自己的 mixin 准备好之前被加载。
// Curios 升级时把五个目标方法重新 javap 一遍，再改 EXPECTED
public final class CurioSealMixinStatus {

    public enum Gate {
        UNKNOWN,
        ACCEPTED,
        REJECTED
    }

    public static final Map<String, List<String>> EXPECTED;

    static {
        Map<String, List<String>> expected = new LinkedHashMap<>();
        expected.put("curios.CuriosEventHandlerMixin", List.of(
                "tick(Lnet/minecraftforge/event/entity/living/LivingEvent$LivingTickEvent;)V",
                "enderManAnger(Lnet/minecraftforge/event/entity/living/EnderManAngerEvent;)V",
                "playerXPPickUp(Lnet/minecraftforge/event/entity/player/PlayerXpEvent$PickupXp;)V",
                "onBreakBlock(Lnet/minecraftforge/event/level/BlockEvent$BreakEvent;)V"));
        expected.put("curios.CuriosUtilHooksMixin", List.of(
                "canNeutralizePiglins(Lnet/minecraft/world/entity/LivingEntity;)Z",
                "canWalkOnPowderSnow(Lnet/minecraft/world/entity/LivingEntity;)Z",
                "isFreezeImmune(Lnet/minecraft/world/entity/LivingEntity;)Z",
                "containsStack(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;)Z",
                "containsTag(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/tags/TagKey;)Z",
                "hasAnyMatching(Lnet/minecraft/world/entity/player/Player;Ljava/util/function/Predicate;)Z"));
        expected.put("curios.CurioInventoryWrapperMixin", List.of(
                "findFirstCurio(Lnet/minecraft/world/item/Item;)Ljava/util/Optional;",
                "findFirstCurio(Ljava/util/function/Predicate;)Ljava/util/Optional;",
                "findCurios(Lnet/minecraft/world/item/Item;)Ljava/util/List;",
                "findCurios(Ljava/util/function/Predicate;)Ljava/util/List;",
                "findCurios([Ljava/lang/String;)Ljava/util/List;",
                "findCurio(Ljava/lang/String;I)Ljava/util/Optional;",
                "getFortuneLevel(Lnet/minecraft/world/level/storage/loot/LootContext;)I",
                "getLootingLevel(Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/entity/LivingEntity;I)I"));
        expected.put("curios.CuriosHelperMixin", List.of(
                "findEquippedCurio(Ljava/util/function/Predicate;Lnet/minecraft/world/entity/LivingEntity;)Ljava/util/Optional;",
                "findEquippedCurio(Lnet/minecraft/world/item/Item;Lnet/minecraft/world/entity/LivingEntity;)Ljava/util/Optional;"));
        expected.put("curios.SPacketSyncStackMixin", List.of(
                "<init>(ILjava/lang/String;ILnet/minecraft/world/item/ItemStack;"
                        + "Ltop/theillusivec4/curios/common/network/server/sync/SPacketSyncStack$HandlerType;Lnet/minecraft/nbt/CompoundTag;)V"));
        EXPECTED = Collections.unmodifiableMap(expected);
    }

    public static final Map<String, String> TARGETS = Map.of(
            "curios.CuriosEventHandlerMixin", "top.theillusivec4.curios.common.event.CuriosEventHandler",
            "curios.CuriosUtilHooksMixin", "top.theillusivec4.curios.mixin.CuriosUtilMixinHooks",
            "curios.CurioInventoryWrapperMixin", "top.theillusivec4.curios.common.capability.CurioInventoryCapability$CurioInventoryWrapper",
            "curios.CuriosHelperMixin", "top.theillusivec4.curios.common.CuriosHelper",
            "curios.SPacketSyncStackMixin", "top.theillusivec4.curios.common.network.server.sync.SPacketSyncStack");

    static volatile Gate gate = Gate.UNKNOWN;
    static volatile String curiosVersion = "";
    static final Map<String, List<String>> MISSING = new ConcurrentHashMap<>();
    static volatile boolean verified;

    private CurioSealMixinStatus() {
    }

    public static Gate gate() {
        return gate;
    }

    public static String curiosVersion() {
        return curiosVersion;
    }

    public static boolean allApplied() {
        if (gate != Gate.ACCEPTED) {
            return false;
        }
        for (String mixin : EXPECTED.keySet()) {
            List<String> missing = MISSING.get(mixin);
            if (missing == null || !missing.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    public static List<String> problems() {
        List<String> out = new ArrayList<>();
        if (gate == Gate.UNKNOWN) {
            // 插件一次都没跑：混入配置整个没加载，和 Curios 版本无关
            out.add("essentialcraft5.mixins.json was not loaded (the mixin plugin never ran; check MixinConfigs in the jar manifest)");
            return out;
        }
        if (gate != Gate.ACCEPTED) {
            out.add("Curios version gate: " + gate + " (" + curiosVersion + ")");
            return out;
        }
        for (String mixin : EXPECTED.keySet()) {
            List<String> missing = MISSING.get(mixin);
            if (missing == null) {
                out.add(mixin + ": not applied");
            } else {
                for (String method : missing) {
                    out.add(mixin + ": " + method);
                }
            }
        }
        return out;
    }

    static void record(String mixin, List<String> missing) {
        MISSING.put(mixin, List.copyOf(missing));
    }
}
