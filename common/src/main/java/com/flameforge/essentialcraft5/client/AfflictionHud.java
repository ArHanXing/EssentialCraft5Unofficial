package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.corruption.Affliction;
import com.flameforge.essentialcraft5.effect.MindfoldParadoxEffect;
import com.flameforge.essentialcraft5.effect.RadiationEffect;
import com.flameforge.essentialcraft5.hoanna.HoannaHazardsConfig;
import com.flameforge.essentialcraft5.hoanna.Radiation;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECBaubles;
import com.flameforge.essentialcraft5.registry.ECHoannaHazards;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.StringUtil;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.bus.api.SubscribeEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// 后遗症和海纳尔辐射都不是药水效果，原版的效果列表里没有，所以在快捷栏左边单独画。
// 辐射常驻，占最靠快捷栏那格，后遗症来去不挤动它；护甲电量条开着时那一格归电量条，整排往左让一格。
@EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class AfflictionHud {

    static final int BOX = 20;
    // 剩余时间的字比方框宽一点
    static final int GAP = 6;
    private static final int FILL = 0xC0180A26;
    private static final int BORDER = 0xFF8A4FC0;
    private static final int TIME_COLOR = 0xFFE6D6FA;
    private static final int CAP_COLOR = 0xFFE08A8A;
    private static final int TOOLTIP_WIDTH = 200;

    static final String REMAINING_KEY = "affliction." + EssentialCraft5.MODID + ".remaining";
    static final String FOOTER_KEY = "affliction." + EssentialCraft5.MODID + ".footer";

    // affliction 为 null 是辐射格：level 是剂量 / 1 万、dose 是剂量，ticks 不用
    record Slot(@Nullable Affliction affliction, int x, int y, int ticks, int level, int dose) {

        boolean radiation() {
            return affliction == null;
        }

        Holder<MobEffect> icon() {
            return affliction == null ? ECHoannaHazards.RADIATION : BuiltInRegistries.MOB_EFFECT.wrapAsHolder(affliction.icon());
        }
    }

    private AfflictionHud() {
    }

    // 快捷栏左边缘在 width / 2 - 91，再空 4；副手格在左边且有东西时占 29 像素，被压制的图标再占 20
    static int hotbarLeft(LocalPlayer player, int width) {
        int right = width / 2 - 91 - 4;
        if (!player.getOffhandItem().isEmpty() && player.getMainArm() == HumanoidArm.RIGHT) {
            right -= 29;
        }
        if (CurioSealClient.showsHotbarIcon(player)) {
            right -= 20;
        }
        return right;
    }

    static List<Slot> layout(LocalPlayer player, int width, int height) {
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null) {
            return List.of();
        }
        int dose = data.getRadiation() > 0 && HoannaHazardsConfig.radiationEnabled() ? data.getRadiation() : 0;
        if (dose <= 0 && data.getAfflictionIds().isEmpty()) {
            return List.of();
        }
        int right = hotbarLeft(player, width);
        if (ArmorChargeHud.shown(player)) {
            right -= BOX + GAP;
        }
        int y = height - BOX - 1;
        List<Slot> slots = new ArrayList<>();
        if (dose > 0) {
            slots.add(new Slot(null, right - BOX, y, 0, Radiation.level(dose), dose));
        }
        for (Affliction affliction : Affliction.all()) {
            int ticks = data.getAfflictionTicks(affliction.id());
            if (ticks > 0) {
                int x = right - BOX - slots.size() * (BOX + GAP);
                slots.add(new Slot(affliction, x, y, ticks, data.getAfflictionLevel(affliction.id()), 0));
            }
        }
        return slots;
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui || player.isSpectator()) {
            return;
        }
        List<Slot> slots = layout(player, width, height);
        if (slots.isEmpty()) {
            return;
        }
        Font font = minecraft.font;
        RenderSystem.enableBlend();
        for (Slot slot : slots) {
            graphics.fill(slot.x(), slot.y(), slot.x() + BOX, slot.y() + BOX, FILL);
            graphics.renderOutline(slot.x(), slot.y(), BOX, BOX, BORDER);
            graphics.setColor(1F, 1F, 1F, slot.radiation() ? 1F : alpha(slot.ticks()));
            graphics.blit(slot.x() + 1, slot.y() + 1, 0, 18, 18, minecraft.getMobEffectTextures().get(slot.icon()));
            graphics.setColor(1F, 1F, 1F, 1F);
            if (slot.radiation()) {
                String loss = RadiationEffect.capLossPercentText(slot.level(), halved(player));
                if (loss != null) {
                    String text = "-" + loss + "%";
                    graphics.drawString(font, text, slot.x() + (BOX - font.width(text)) / 2, slot.y() - 9, CAP_COLOR, true);
                }
            } else if (slot.affliction().showsTime()) {
                String time = StringUtil.formatTickDuration(slot.ticks(), SharedConstants.TICKS_PER_SECOND);
                graphics.drawString(font, time, slot.x() + (BOX - font.width(time)) / 2, slot.y() - 9, TIME_COLOR, true);
            }
            // 只有 MRU 腐化和辐射的等级会变、而且决定扣血 / 压上限的几率，写在角上；别的固定 II 级，提示框里看
            if ((slot.radiation() || slot.affliction() == Affliction.MRU_CORRUPTION) && slot.level() > 0) {
                String level = String.valueOf(slot.level() + 1);
                graphics.pose().pushPose();
                graphics.pose().translate(0F, 0F, 200F);
                graphics.drawString(font, level, slot.x() + BOX - 1 - font.width(level), slot.y() + BOX - 8, 0xFFFFFFFF, true);
                graphics.pose().popPose();
            }
        }
        RenderSystem.disableBlend();
    }

    // δ 指环让辐射压的级数减半，上限按实际压的写
    private static boolean halved(LocalPlayer player) {
        return CuriosCompat.has(player, ECBaubles.HALVES_RADIATION);
    }

    // 闪烁照原版 Gui.renderEffects 的算法
    static float alpha(int ticks) {
        if (ticks > 200) {
            return 1F;
        }
        int m = 10 - ticks / 20;
        return Mth.clamp(ticks / 10F / 5F * 0.5F, 0F, 0.5F)
                + Mth.cos(ticks * (float) Math.PI / 5F) * Mth.clamp(m / 10F * 0.25F, 0F, 0.25F);
    }

    // 容器界面盖住的地方不出，免得和物品的提示框打架
    @SubscribeEvent
    public static void onAfflictionScreenRender(ScreenEvent.Render.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui || player.isSpectator()) {
            return;
        }
        int mouseX = event.getMouseX();
        int mouseY = event.getMouseY();
        if (event.getScreen() instanceof AbstractContainerScreen<?> screen
                && mouseX >= screen.getGuiLeft() && mouseX < screen.getGuiLeft() + screen.getXSize()
                && mouseY >= screen.getGuiTop() && mouseY < screen.getGuiTop() + screen.getYSize()) {
            return;
        }
        int width = minecraft.getWindow().getGuiScaledWidth();
        int height = minecraft.getWindow().getGuiScaledHeight();
        for (Slot slot : layout(player, width, height)) {
            if (mouseX >= slot.x() && mouseX < slot.x() + BOX && mouseY >= slot.y() && mouseY < slot.y() + BOX) {
                List<FormattedCharSequence> lines = slot.radiation()
                        ? radiationTooltip(minecraft.font, slot, player) : tooltip(minecraft.font, slot);
                event.getGuiGraphics().renderTooltip(minecraft.font, lines, mouseX, mouseY);
                return;
            }
        }
    }

    static List<FormattedCharSequence> tooltip(Font font, Slot slot) {
        List<FormattedCharSequence> lines = new ArrayList<>();
        MutableComponent name = Component.translatable(slot.affliction().nameKey());
        if (slot.level() > 0) {
            name.append(" ").append(Component.translatable("enchantment.level." + (slot.level() + 1)));
        }
        lines.add(name.withStyle(ChatFormatting.LIGHT_PURPLE).getVisualOrderText());
        lines.addAll(font.split(Component.translatable(slot.affliction().descKey()).withStyle(ChatFormatting.GRAY), TOOLTIP_WIDTH));
        Component state = slot.affliction().showsTime()
                ? Component.translatable(REMAINING_KEY, StringUtil.formatTickDuration(slot.ticks(), SharedConstants.TICKS_PER_SECOND))
                : Component.translatable(MindfoldParadoxEffect.SUBTITLE_KEY);
        lines.add(state.copy().withStyle(ChatFormatting.WHITE).getVisualOrderText());
        lines.addAll(font.split(Component.translatable(FOOTER_KEY).withStyle(ChatFormatting.DARK_GRAY), TOOLTIP_WIDTH));
        return lines;
    }

    static List<FormattedCharSequence> radiationTooltip(Font font, Slot slot, LocalPlayer player) {
        List<FormattedCharSequence> lines = new ArrayList<>();
        MutableComponent name = ECHoannaHazards.RADIATION.get().getDisplayName().copy();
        if (slot.level() >= 1 && slot.level() <= 9) {
            name.append(" ").append(Component.translatable("enchantment.level." + (slot.level() + 1)));
        } else if (slot.level() > 9) {
            name.append(" " + (slot.level() + 1));
        }
        lines.add(name.withStyle(ChatFormatting.LIGHT_PURPLE).getVisualOrderText());
        lines.addAll(font.split(Component.translatable(RadiationEffect.DESC_KEY).withStyle(ChatFormatting.GRAY), TOOLTIP_WIDTH));
        int rate = Radiation.netPerCycle(player, slot.dose());
        String rateText = rate > 0 ? "+" + rate : Integer.toString(rate);
        lines.add(Component.translatable(RadiationEffect.DOSE_KEY, String.format(Locale.ROOT, "%,d", slot.dose()), rateText)
                .withStyle(rate > 0 ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.WHITE).getVisualOrderText());
        String loss = RadiationEffect.capLossPercentText(slot.level(), halved(player));
        if (loss != null) {
            lines.add(Component.translatable(RadiationEffect.CAP_KEY, loss).withStyle(ChatFormatting.RED).getVisualOrderText());
        }
        lines.addAll(font.split(Component.translatable(RadiationEffect.FOOTER_KEY).withStyle(ChatFormatting.DARK_GRAY), TOOLTIP_WIDTH));
        return lines;
    }

    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class AfflictionHudRegistration {

        private AfflictionHudRegistration() {
        }

        @SubscribeEvent
        public static void registerAfflictionOverlay(RegisterGuiLayersEvent event) {
            event.registerAbove(VanillaGuiLayers.HOTBAR, EssentialCraft5.id("afflictions"), AfflictionHud::render);
        }
    }
}
