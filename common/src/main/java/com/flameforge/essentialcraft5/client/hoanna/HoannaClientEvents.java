package com.flameforge.essentialcraft5.client.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.hoanna.HoannaEventState;
import com.flameforge.essentialcraft5.hoanna.HoannaTide;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;
import com.flameforge.essentialcraft5.network.S2CHoannaEventPacket;
import com.flameforge.essentialcraft5.network.S2CHoannaJoltPacket;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

// 离开海纳尔立刻清零、不淡出：换世界时画面本来就整个换了。
// 淡入淡出的状态机在 common 的 HoannaEventState，GameTest 测它。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class HoannaClientEvents {

    // 画面每刻都取，正常只攒 0~1 个
    public static final int MAX_JOLTS = 8;

    public record Jolt(float strength, long gameTime) {
    }

    private static final HoannaEventState STATE = new HoannaEventState();
    private static final List<Jolt> JOLTS = new ArrayList<>(MAX_JOLTS);
    @Nullable
    private static HoannaEvent showroomEvent;
    private static float showroomFade;
    @Nullable
    private static volatile Float showroomTide;

    private HoannaClientEvents() {
    }

    public static void onEventPacket(S2CHoannaEventPacket packet) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            STATE.clear();
            return;
        }
        STATE.accept(packet.event(), packet.remaining(), packet.total(), level.getGameTime());
    }

    public static void onJoltPacket(S2CHoannaJoltPacket packet) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !ECHoanna.isHoanna(level) || packet.strength() <= 0) {
            return;
        }
        if (JOLTS.size() >= MAX_JOLTS) {
            JOLTS.remove(0);
        }
        JOLTS.add(new Jolt(packet.scale(), level.getGameTime()));
    }

    public static boolean inHoanna() {
        return ECHoanna.isHoanna(Minecraft.getInstance().level);
    }

    public static float fade(HoannaEvent event, float partialTick) {
        ClientLevel level = Minecraft.getInstance().level;
        if (event.isNone() || !ECHoanna.isHoanna(level)) {
            return 0F;
        }
        HoannaEvent forced = showroomEvent;
        if (forced != null) {
            return forced == event ? showroomFade : 0F;
        }
        return STATE.fade(event, level.getGameTime() + (double) partialTick);
    }

    public static HoannaEvent current() {
        if (!inHoanna()) {
            return HoannaEvent.NONE;
        }
        HoannaEvent forced = showroomEvent;
        return forced != null ? forced : STATE.current();
    }

    // 和服务端同一个 HoannaTide.value，开关是同步来的服务端配置
    public static float tide(@Nullable ClientLevel level) {
        Float forced = showroomTide;
        return forced != null ? forced : HoannaTide.value(level);
    }

    public static int remainingTicks() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null || showroomEvent != null ? 0 : STATE.remaining(level.getGameTime());
    }

    public static int totalTicks() {
        return showroomEvent != null ? 0 : STATE.total();
    }

    public static List<Jolt> consumeJolts() {
        if (JOLTS.isEmpty()) {
            return List.of();
        }
        List<Jolt> out = List.copyOf(JOLTS);
        JOLTS.clear();
        return out;
    }

    // 只读用，别从画面代码里喂包
    public static HoannaEventState state() {
        return STATE;
    }

    public static void setShowroomOverride(HoannaEvent event, float fade) {
        showroomEvent = event;
        showroomFade = Math.max(0F, Math.min(1F, fade));
    }

    public static void clearShowroomOverride() {
        showroomEvent = null;
        showroomFade = 0F;
        showroomTide = null;
    }

    public static void setShowroomTide(@Nullable Float tide) {
        showroomTide = tide == null ? null : Math.max(0F, Math.min(1F, tide));
    }

    @SubscribeEvent
    public static void onHoannaClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        // 服务端在换维度 / 登录之后才发状态包（重生包先到、客户端世界先换成海纳尔），所以这里清掉的只会是离开海纳尔之前的旧状态
        if (!inHoanna()) {
            STATE.clear();
            JOLTS.clear();
        }
    }

    @SubscribeEvent
    public static void onHoannaLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        STATE.clear();
        JOLTS.clear();
        clearShowroomOverride();
    }
}
