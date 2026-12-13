package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IMRUHandlerItem;
import com.flameforge.essentialcraft5.blockentity.ChargingChamberBlockEntity;
import com.flameforge.essentialcraft5.item.armor.ArmorCharge;
import com.flameforge.essentialcraft5.item.armor.ArmorParts;
import com.flameforge.essentialcraft5.item.armor.IMRUShieldArmor;
import com.flameforge.essentialcraft5.item.armor.MRUShield;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.bus.api.SubscribeEvent;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// 读的是身上盔甲的物品数据，服务端本来就同步，不用另加包。
// 电量条占最靠快捷栏的那一格，后遗症往左让；[hud] armor_charge 关了就不让。
@EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class ArmorChargeHud {

    private static final int BOX = AfflictionHud.BOX;
    private static final int FILL = 0xC0180A26;
    private static final int BORDER = 0xFF8A4FC0;
    // 半透明，压在上面的图标还看得清
    private static final int GAUGE = 0x99B58CFF;
    private static final int TEXT_COLOR = 0xFFE6D6FA;
    private static final int LOW_COLOR = 0xFFE08A8A;
    static final int LOW_PERCENT = 20;
    private static final int TOOLTIP_WIDTH = 200;
    private static final ArmorItem.Type[] ICON_ORDER = {ArmorItem.Type.CHESTPLATE, ArmorItem.Type.HELMET, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS};

    static final String NAME_KEY = "hud." + EssentialCraft5.MODID + ".armor_charge";
    static final String TOTAL_KEY = "hud." + EssentialCraft5.MODID + ".armor_charge.total";
    static final String PIECE_KEY = "hud." + EssentialCraft5.MODID + ".armor_charge.piece";
    static final String DESC_KEY = "hud." + EssentialCraft5.MODID + ".armor_charge.desc";
    static final String DESC_CHAMBER_KEY = "hud." + EssentialCraft5.MODID + ".armor_charge.desc.chamber";
    static final String HITS_KEY = "tooltip." + EssentialCraft5.MODID + ".armor_charge.full_hits";
    static final String FREE_KEY = "tooltip." + EssentialCraft5.MODID + ".armor_charge.free";
    static final String WITH_MRU_KEY = "tooltip." + EssentialCraft5.MODID + ".armor_charge.with_mru";
    static final String WITH_MRU_FREE_KEY = "tooltip." + EssentialCraft5.MODID + ".armor_charge.with_mru.free";
    // 要和 MRUStaffItem.mruTooltip 用的键一致，提示行插在它后面
    private static final String MRU_LINE_KEY = "tooltip." + EssentialCraft5.MODID + ".mru";

    /**
     * 同一刻里电量条和后遗症排版每帧都要问一次合计，按（玩家对象、tickCount）缓存一份。
     * 玩家用弱引用：退到标题画面以后不再画，强引用会把上一个世界整个留在内存里。
     */
    private static WeakReference<LocalPlayer> cachedPlayer = new WeakReference<>(null);
    private static int cachedTick = Integer.MIN_VALUE;
    private static ArmorCharge.Total cachedTotal = ArmorCharge.Total.NONE;

    private ArmorChargeHud() {
    }

    static ArmorCharge.Total total(LocalPlayer player) {
        if (player != cachedPlayer.get() || player.tickCount != cachedTick) {
            cachedPlayer = new WeakReference<>(player);
            cachedTick = player.tickCount;
            cachedTotal = ArmorCharge.worn(player);
        }
        return cachedTotal;
    }

    static boolean shown(LocalPlayer player) {
        return HudClientConfig.armorCharge() && !player.isSpectator() && total(player).any();
    }

    private static int boxX(LocalPlayer player, int width) {
        return AfflictionHud.hotbarLeft(player, width) - BOX;
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui || !shown(player)) {
            return;
        }
        ArmorCharge.Total total = total(player);
        int x = boxX(player, width);
        int y = height - BOX - 1;
        int inner = BOX - 2;
        RenderSystem.enableBlend();
        graphics.fill(x, y, x + BOX, y + BOX, FILL);
        int filled = Math.round(inner * total.fraction());
        if (filled == 0 && total.stored() > 0L) {
            filled = 1;
        }
        if (filled > 0) {
            graphics.fill(x + 1, y + 1 + inner - filled, x + 1 + inner, y + 1 + inner, GAUGE);
        }
        graphics.renderOutline(x, y, BOX, BOX, BORDER);
        ItemStack icon = iconPiece(player);
        if (!icon.isEmpty()) {
            graphics.renderItem(icon, x + 2, y + 2);
        }
        int percent = total.percent();
        String text = percent + "%";
        graphics.drawString(minecraft.font, text, x + (BOX - minecraft.font.width(text)) / 2, y - 9,
                percent < LOW_PERCENT ? LOW_COLOR : TEXT_COLOR, true);
        RenderSystem.disableBlend();
    }

    private static ItemStack iconPiece(LocalPlayer player) {
        for (ArmorItem.Type type : ICON_ORDER) {
            ItemStack stack = MRUShield.wornPiece(player, type);
            if (stack != null) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    // 容器界面盖住的地方不出，免得和物品的提示框打架
    @SubscribeEvent
    public static void onArmorChargeScreenRender(ScreenEvent.Render.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui || !shown(player)) {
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
        int x = boxX(player, width);
        int y = height - BOX - 1;
        if (mouseX >= x && mouseX < x + BOX && mouseY >= y && mouseY < y + BOX) {
            event.getGuiGraphics().renderTooltip(minecraft.font, tooltip(minecraft.font, player), mouseX, mouseY);
        }
    }

    // charge_worn_armor 是 SERVER 配置，客户端读的是进服时同步过来的那份
    static List<FormattedCharSequence> tooltip(Font font, LocalPlayer player) {
        List<FormattedCharSequence> lines = new ArrayList<>();
        ArmorCharge.Total total = total(player);
        lines.add(Component.translatable(NAME_KEY).withStyle(ChatFormatting.LIGHT_PURPLE).getVisualOrderText());
        lines.add(Component.translatable(TOTAL_KEY, grouped(total.stored()), grouped(total.max())).withStyle(ChatFormatting.WHITE).getVisualOrderText());
        for (ArmorItem.Type type : ArmorParts.player()) {
            ItemStack stack = MRUShield.wornPiece(player, type);
            IMRUHandlerItem handler = stack == null ? null : ECCapabilities.mruItem(stack).orElse(null);
            if (handler != null) {
                lines.add(Component.translatable(PIECE_KEY, stack.getHoverName(), grouped(handler.getMRU()), grouped(handler.getMaxMRU()))
                        .withStyle(ChatFormatting.GRAY).getVisualOrderText());
            }
        }
        lines.addAll(font.split(Component.translatable(DESC_KEY).withStyle(ChatFormatting.DARK_GRAY), TOOLTIP_WIDTH));
        if (ChargingChamberBlockEntity.Config.chargesWornArmor()) {
            lines.addAll(font.split(Component.translatable(DESC_CHAMBER_KEY).withStyle(ChatFormatting.DARK_GRAY), TOOLTIP_WIDTH));
        }
        return lines;
    }

    private static String grouped(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    @SubscribeEvent
    public static void onArmorChargeTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof IMRUShieldArmor) || AttunementTooltips.holdsBackNotes(event)) {
            // 同调装备没按住 Shift 时 MRU 行收起来了，这一句跟着收
            return;
        }
        Level level = event.getEntity() != null ? event.getEntity().level() : Minecraft.getInstance().level;
        // 没进世界（标题画面）时没有伤害类型注册表，不写这一行
        DamageSource source = level == null ? null : ArmorCharge.samplePhysical(level);
        if (source == null) {
            return;
        }
        int hits = ArmorCharge.fullChargeHits(stack, source);
        if (hits == ArmorCharge.NOT_SHIELDED) {
            return;
        }
        List<Component> tooltip = event.getToolTip();
        int at = mruLine(tooltip);
        if (at >= 0) {
            // 找到 MRU 那一行就把满电次数并进去，原地替换，省一行
            Component mru = tooltip.get(at);
            Component merged = hits == ArmorCharge.FREE
                    ? Component.translatable(WITH_MRU_FREE_KEY, mru)
                    : Component.translatable(WITH_MRU_KEY, mru, Math.round(ArmorCharge.SAMPLE_DAMAGE), grouped(hits));
            tooltip.set(at, merged.copy().withStyle(mru.getStyle()));
            return;
        }
        Component line = hits == ArmorCharge.FREE
                ? Component.translatable(FREE_KEY).withStyle(ChatFormatting.GRAY)
                : Component.translatable(HITS_KEY, Math.round(ArmorCharge.SAMPLE_DAMAGE), grouped(hits)).withStyle(ChatFormatting.GRAY);
        tooltip.add(line);
    }

    private static int mruLine(List<Component> tooltip) {
        for (int i = 0; i < tooltip.size(); i++) {
            if (tooltip.get(i).getContents() instanceof TranslatableContents contents && MRU_LINE_KEY.equals(contents.getKey())) {
                return i;
            }
        }
        return -1;
    }

    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ArmorChargeHudRegistration {

        private ArmorChargeHudRegistration() {
        }

        @SubscribeEvent
        public static void registerArmorChargeOverlay(RegisterGuiLayersEvent event) {
            event.registerAbove(VanillaGuiLayers.HOTBAR, EssentialCraft5.id("armor_charge"), ArmorChargeHud::render);
        }
    }
}
