package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.event.CurioSealEvent;
import com.flameforge.essentialcraft5.compat.curio.CurioSeal;
import com.flameforge.essentialcraft5.compat.curio.CurioSealClientConfig;
import com.flameforge.essentialcraft5.compat.curio.CurioSealClientState;
import com.flameforge.essentialcraft5.compat.curio.CurioSealConfig;
import com.flameforge.essentialcraft5.item.SealNotifier;
import com.flameforge.essentialcraft5.network.S2CComputerTerminalPacket;
import com.flameforge.essentialcraft5.network.S2CComputerTerminalPacket.FieldState;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

// 功能槽按格子背后的物品栏对象认（SlotItemHandler.getItemHandler() 是不是 getStacks()），不认 Curios 内部包里的格子类，不 mixin 界面类。
// 罩和角标画在 ContainerScreenEvent.Render.Foreground：格子、按钮画完了，手上的物品和提示框还没画；画在 Render.Post 会压到提示框上。
// z 取 1.20.1 的数：格子里的物品 250 ± 9，数量字 300，手上的物品下沿约 373，提示框 400；罩走做深度测试的 RenderType.gui()，低于物品就被挡住。
// 单人游戏两端在同一个 JVM，服务端那份 CurioSealEvent 也会到这里，所以只认客户端世界里的本地玩家。
@EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class CurioSealClient {

    public static final ResourceLocation ICON = EssentialCraft5.id("textures/gui/curio_sealed.png");
    // 取 GuideTheme.BAND #261A38，60% 不透明
    private static final int VEIL = 0x99261A38;
    /** 暗紫罩的 z：高过格子里的物品（250 ± 9）和数量字（300），低过手上拿着的物品（下沿约 373）和提示框（400），见类注释 */
    private static final float VEIL_Z = 310F;
    private static final float ICON_Z = 320F;
    /** Curios 背包按钮的类（在它的客户端内部包里，按名字认） */
    private static final String CURIOS_BUTTON = "top.theillusivec4.curios.client.gui.CuriosButton";
    // 同 CodexTheme.FOCUS
    private static final int SEALED_COLOR = 0xF040E8;
    private static final String MSG = "message.essentialcraft5.curio_seal.";

    private static final SealNotifier.VictimDebounce DEBOUNCE = new SealNotifier.VictimDebounce();
    /** 客户端自己数的刻（被压制提示的去抖用；只在主线程读写） */
    private static long clientTicks;

    /** 最近收到的终端数据（只带状态的和带名单的都记；只在主线程写） */
    @Nullable
    private static volatile S2CComputerTerminalPacket terminal;
    @Nullable
    private static volatile S2CComputerTerminalPacket terminalDetail;
    @Nullable
    private static volatile S2CComputerTerminalPacket showroomTerminal;

    private CurioSealClient() {
    }

    public static boolean localSealed() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && CurioSeal.isSealed(player);
    }

    public static void onTerminalPacket(S2CComputerTerminalPacket packet) {
        terminal = packet;
        if (packet.detail()) {
            terminalDetail = packet;
        }
    }

    @Nullable
    public static S2CComputerTerminalPacket terminalData() {
        S2CComputerTerminalPacket override = showroomTerminal;
        return override != null ? override : terminal;
    }

    @Nullable
    public static S2CComputerTerminalPacket terminalDetail() {
        S2CComputerTerminalPacket override = showroomTerminal;
        return override != null ? override : terminalDetail;
    }

    public static FieldState fieldState() {
        S2CComputerTerminalPacket data = terminalData();
        return data == null ? FieldState.OFF : data.state();
    }

    public static void setShowroomTerminal(@Nullable S2CComputerTerminalPacket packet) {
        showroomTerminal = packet;
    }

    public static void setShowroomSealed(boolean sealed, List<String> sources) {
        CurioSealClientState.setShowroomSealed(sealed, sources);
    }

    public static Component sourcesText(List<String> names, int more) {
        if (names.isEmpty()) {
            return Component.translatable(MSG + "someone");
        }
        Component head = SealNotifier.names(names);
        return more > 0 ? Component.translatable("message.essentialcraft5.computer_seal.more", head, names.size() + more) : head;
    }

    private static Set<Object> functionalHandlers(Player player) {
        Set<Object> handlers = Collections.newSetFromMap(new IdentityHashMap<>());
        CuriosApi.getCuriosInventory(player).ifPresent(inventory -> {
            for (ICurioStacksHandler handler : inventory.getCurios().values()) {
                handlers.add(handler.getStacks());
            }
        });
        return handlers;
    }

    /** 这件物品正放在本地玩家的某个功能槽里（按对象比） */
    private static boolean inFunctionalSlot(Player player, ItemStack stack) {
        boolean[] found = {false};
        CuriosApi.getCuriosInventory(player).ifPresent(inventory -> {
            for (ICurioStacksHandler handler : inventory.getCurios().values()) {
                for (int i = 0; i < handler.getSlots() && !found[0]; i++) {
                    found[0] = handler.getStacks().getStackInSlot(i) == stack;
                }
            }
        });
        return found[0];
    }

    private static void blitIcon(GuiGraphics graphics, int x, int y, int size) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(ICON, x, y, size, size, 0F, 0F, 16, 16, 16, 16);
        RenderSystem.disableBlend();
    }

    // 这一层的坐标原点已平移到界面左上角（leftPos, topPos）
    @SubscribeEvent
    public static void onCurioSealSlotsForeground(ContainerScreenEvent.Render.Foreground event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !CurioSeal.isSealed(player)) {
            return;
        }
        AbstractContainerScreen<?> screen = event.getContainerScreen();
        GuiGraphics graphics = event.getGuiGraphics();
        Set<Object> handlers = functionalHandlers(player);
        if (!handlers.isEmpty()) {
            for (Slot slot : screen.getMenu().slots) {
                if (!slot.isActive() || !(slot instanceof SlotItemHandler handlerSlot) || !handlers.contains(handlerSlot.getItemHandler())) {
                    continue;
                }
                ItemStack stack = slot.getItem();
                if (!stack.isEmpty() && CurioSeal.isExempt(stack)) {
                    continue;
                }
                graphics.pose().pushPose();
                graphics.pose().translate(0F, 0F, VEIL_Z);
                graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, VEIL);
                graphics.pose().translate(0F, 0F, ICON_Z - VEIL_Z);
                blitIcon(graphics, slot.x, slot.y, 16);
                graphics.pose().popPose();
            }
        }
        renderButtonBadges(screen, graphics);
    }

    // 创造背包不在「物品栏」那一页时，Curios 把按钮设成不可用、不画，visible 却仍是 true，所以还要看 active
    private static void renderButtonBadges(AbstractContainerScreen<?> screen, GuiGraphics graphics) {
        for (GuiEventListener child : screen.children()) {
            if (child instanceof AbstractWidget widget && widget.visible && widget.active && CURIOS_BUTTON.equals(child.getClass().getName())) {
                // 按钮坐标是屏幕坐标，这一层的原点在界面左上角
                int x = widget.getX() - screen.getGuiLeft() + widget.getWidth() - 5;
                int y = widget.getY() - screen.getGuiTop() - 3;
                graphics.pose().pushPose();
                graphics.pose().translate(0F, 0F, ICON_Z);
                blitIcon(graphics, x, y, 8);
                graphics.pose().popPose();
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onCurioSealTooltip(ItemTooltipEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        ItemStack stack = event.getItemStack();
        if (player == null || stack.isEmpty() || !CurioSeal.isSealed(player) || CurioSeal.isExempt(stack) || !inFunctionalSlot(player, stack)) {
            return;
        }
        event.getToolTip().add(Component.translatable("tooltip.essentialcraft5.curio_seal.sealed").withStyle(style -> style.withColor(SEALED_COLOR)));
        List<String> names = CurioSealClientState.localSources();
        int more = CurioSealClientState.localMoreSources();
        if (!names.isEmpty() || more > 0) {
            event.getToolTip().add(Component.translatable("tooltip.essentialcraft5.curio_seal.sources",
                    sourcesText(names, more)).withStyle(ChatFormatting.GRAY));
        } else if (fieldState() == FieldState.RUNNING) {
            // 名单不含本人：空着又在运转，就是自己的场在压自己
            event.getToolTip().add(Component.translatable("tooltip.essentialcraft5.curio_seal.sources.self").withStyle(ChatFormatting.GRAY));
        }
    }

    private static void renderHotbarIcon(GuiGraphics graphics, DeltaTracker delta) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui || !showsHotbarIcon(player)) {
            return;
        }
        // 快捷栏左边缘在 width / 2 - 91；副手格在左边（主手在右）且有东西时占了左边 29 像素
        int x = width / 2 - 91 - 4 - 16;
        if (!player.getOffhandItem().isEmpty() && player.getMainArm() == HumanoidArm.RIGHT) {
            x -= 29;
        }
        blitIcon(graphics, x, height - 19, 16);
    }

    static boolean showsHotbarIcon(LocalPlayer player) {
        return !player.isSpectator() && CurioSealClientConfig.hudIcon() && CurioSeal.isSealed(player);
    }

    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class CurioSealClientRegistration {

        private CurioSealClientRegistration() {
        }

        @SubscribeEvent
        public static void registerCurioSealOverlays(RegisterGuiLayersEvent event) {
            event.registerAbove(VanillaGuiLayers.HOTBAR, EssentialCraft5.id("curio_seal"), CurioSealClient::renderHotbarIcon);
        }
    }

    // 名单是服务端去掉本人以后的，穿戴者的场运转时也压他自己：名单空、余数 0 就是只被自己的场压着，
    // 这时什么都不出（屏幕顶上的紫圆已经亮着），解除时也不出「恢复生效」。
    @SubscribeEvent
    public static void onCurioSealNotice(CurioSealEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || event.getEntity() != player || !event.getEntity().level().isClientSide) {
            return;
        }
        if (event.isSealed()) {
            boolean selfOnly = event.getSourceNames().isEmpty() && event.getMoreSources() == 0;
            notifySealed(player, DEBOUNCE.onSealed(clientTicks, selfOnly), event.getSourceNames(), event.getMoreSources());
        } else if (DEBOUNCE.onReleased(clientTicks)) {
            player.displayClientMessage(Component.translatable(MSG + "released").withStyle(ChatFormatting.GRAY), true);
        }
    }

    private static void notifySealed(LocalPlayer player, SealNotifier.VictimDebounce.Kind kind, List<String> names, int more) {
        Component who = sourcesText(names, more);
        switch (kind) {
            case FIRST -> player.displayClientMessage(Component.translatable(MSG + "first", who,
                    CurioSealConfig.values().radius() + 2).withStyle(ChatFormatting.LIGHT_PURPLE), false);
            case SEALED -> {
                player.displayClientMessage(Component.translatable(MSG + "sealed", who).withStyle(ChatFormatting.LIGHT_PURPLE), true);
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BEACON_DEACTIVATE, 1.4F, 0.4F));
            }
            case QUIET, SELF -> {
                // 解除后不久又被压制、或只被自己的场压着：只靠图标
            }
        }
    }

    @SubscribeEvent
    public static void onCurioSealClientTick(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().level != null) {
            clientTicks++;
            if (DEBOUNCE.selfOnly()) {
                // 只被自己的场压着时别人的场也罩上来：状态没翻转、不发事件，只有名单由空变成有人（服务端补发的名字包）
                LocalPlayer player = Minecraft.getInstance().player;
                List<String> names = CurioSealClientState.localSources();
                if (player != null && CurioSeal.isSealed(player) && (!names.isEmpty() || CurioSealClientState.localMoreSources() > 0)) {
                    SealNotifier.VictimDebounce.Kind kind = DEBOUNCE.onOthersJoined(clientTicks);
                    if (kind != null) {
                        notifySealed(player, kind, names, CurioSealClientState.localMoreSources());
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onCurioSealLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        DEBOUNCE.reset();
        terminal = null;
        terminalDetail = null;
    }

    @SubscribeEvent
    public static void onCurioSealLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        DEBOUNCE.reset();
        terminal = null;
        terminalDetail = null;
    }
}
