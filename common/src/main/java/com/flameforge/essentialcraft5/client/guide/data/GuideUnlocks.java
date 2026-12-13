package com.flameforge.essentialcraft5.client.guide.data;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Map;

// 原作研究书按物品 NBT 的等级解锁分类，移植后改用进度：服务端本来就把进度同步给客户端，不用另做网络包，数据包作者也能自己加。
// 已完成的进度一定可见、一定会发给客户端；没 display 的进度完成前不发，查不到按未完成算正合适；刚进世界还没收到包时也按未完成，界面每帧重查。
// 完成情况在 ClientAdvancements 的私有字段 progress 里，没有 getter、监听器被进度界面占着，只能反射；按字段类型找、不靠字段名，开发和正式环境都能用。
// 找不到时解锁按全部已解锁（说明书锁错了比放开更糟），完成按全部未完成，只报一次错。
public final class GuideUnlocks {

    @Nullable
    private static Field progressField;
    private static boolean lookupFailed;

    private GuideUnlocks() {
    }

    public static boolean isUnlocked(@Nullable ResourceLocation advancement) {
        if (advancement == null) {
            return true;
        }
        Boolean done = state(advancement);
        return done == null || done;
    }

    public static boolean isDone(@Nullable ResourceLocation advancement) {
        if (advancement == null) {
            return false;
        }
        return Boolean.TRUE.equals(state(advancement));
    }

    @Nullable
    private static Boolean state(ResourceLocation advancement) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) {
            return false;
        }
        ClientAdvancements advancements = connection.getAdvancements();
        AdvancementHolder target = advancements.get(advancement);
        if (target == null) {
            // 客户端只收到可见的进度；已完成的一定可见，所以查不到的肯定没完成
            return false;
        }
        Map<AdvancementHolder, AdvancementProgress> progress = progress(advancements);
        if (progress == null) {
            return null;
        }
        AdvancementProgress state = progress.get(target);
        return state != null && state.isDone();
    }

    public static Component hint(ResourceLocation advancement) {
        return hint(advancement, null);
    }

    // 隐藏进度没有 display，默认那句只能说「完成某个进度」，锁在隐藏进度上的条目要写 locked_hint 告诉玩家去哪做
    public static Component hint(ResourceLocation advancement, @Nullable Component custom) {
        if (custom != null) {
            return custom;
        }
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection != null) {
            AdvancementHolder target = connection.getAdvancements().get(advancement);
            if (target != null && target.value().display().isPresent()) {
                return Component.translatable("guide.essentialcraft5.locked.advancement", target.value().display().get().getTitle());
            }
        }
        return Component.translatable("guide.essentialcraft5.locked.unknown");
    }

    private static boolean isProgressMap(Type type) {
        return type instanceof ParameterizedType parameterized && parameterized.getActualTypeArguments().length == 2
                && parameterized.getActualTypeArguments()[0] == AdvancementHolder.class
                && parameterized.getActualTypeArguments()[1] == AdvancementProgress.class;
    }

    @SuppressWarnings("unchecked")
    @Nullable
    private static Map<AdvancementHolder, AdvancementProgress> progress(ClientAdvancements advancements) {
        if (progressField == null && !lookupFailed) {
            Field found = null;
            for (Field field : ClientAdvancements.class.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || !Map.class.isAssignableFrom(field.getType())) {
                    continue;
                }
                // 泛型是 Map<AdvancementHolder, AdvancementProgress> 的最可靠（别的模组用 mixin 往这个类里加 Map 字段也不会认错）；
                // 泛型信息读不到时退而取第一个 Map 字段
                if (isProgressMap(field.getGenericType())) {
                    found = field;
                    break;
                }
                if (found == null) {
                    found = field;
                }
            }
            if (found != null) {
                try {
                    found.setAccessible(true);
                    progressField = found;
                } catch (RuntimeException e) {
                    EssentialCraft5.LOGGER.error("[指南] 读不到客户端进度，按进度解锁的条目将全部显示、步骤不打勾", e);
                    lookupFailed = true;
                }
            }
            if (progressField == null && !lookupFailed) {
                EssentialCraft5.LOGGER.error("[指南] ClientAdvancements 里找不到进度表，按进度解锁的条目将全部显示、步骤不打勾");
                lookupFailed = true;
            }
        }
        if (progressField == null) {
            return null;
        }
        try {
            return (Map<AdvancementHolder, AdvancementProgress>) progressField.get(advancements);
        } catch (IllegalAccessException | RuntimeException e) {
            lookupFailed = true;
            progressField = null;
            EssentialCraft5.LOGGER.error("[指南] 读客户端进度失败，按进度解锁的条目将全部显示、步骤不打勾", e);
            return null;
        }
    }
}
