package com.flameforge.essentialcraft5.client.guide;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.datafixers.util.Either;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

// 挂在 RenderTooltipEvent.GatherComponents 上：只有真正画出来的提示框才触发，不会像 ItemTooltipEvent 混进 JEI 搜索索引、创造模式搜索的离屏提示
// 进度圈做成提示框里的一行，位置、换行、遮挡交给原版排版；计时按墙钟，中间有一帧没画这个提示或松开 Ctrl 就从头来
// 打开一次后要先松开 Ctrl 才能再触发：回到物品栏时手往往还按着；松开每 tick 查一次，在手册里、空白处松开的也算
// 不在绘制途中换界面，用 Minecraft#tell 排到下一帧开头再打开；Mac 上 hasControlDown 查的就是 Cmd
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class GuideLookup {

    public static final long HOLD_MS = 700L;
    private static final long GAP_MS = 150L;

    @Nullable
    private static Item holdItem;
    private static long holdStart;
    private static long lastSeen;
    private static boolean armed = true;

    private GuideLookup() {
    }

    public record Hint(float progress) implements TooltipComponent {
    }

    @SubscribeEvent
    public static void onGatherTooltip(RenderTooltipEvent.GatherComponents event) {
        ItemStack stack = event.getItemStack();
        Minecraft minecraft = Minecraft.getInstance();
        Screen screen = minecraft.screen;
        if (stack.isEmpty() || minecraft.player == null || screen == null || screen instanceof GuideScreen) {
            return;
        }
        if (!GuideClient.hasBook(minecraft.player)) {
            return;
        }
        GuideView view = GuideView.current();
        GuideView.Target target = view.find(stack.getItem());
        GuideView.EntryView entry = target == null ? null : view.entries.get(target.entryKey());
        if (entry == null || view.lockedBy(entry) != null) {
            return;
        }
        try {
            event.getTooltipElements().add(Either.right(new Hint(progress(minecraft, screen, stack))));
        } catch (UnsupportedOperationException e) {
            // 别的模组用 renderComponentTooltipFromElements 传了个不可变列表进来：这个提示框就不加这一行
        }
    }

    private static float progress(Minecraft minecraft, Screen screen, ItemStack stack) {
        long now = Util.getMillis();
        if (!Screen.hasControlDown()) {
            armed = true;
            holdStart = 0L;
            return 0F;
        }
        if (!armed) {
            return 0F;
        }
        if (holdStart == 0L || holdItem != stack.getItem() || now - lastSeen > GAP_MS) {
            holdStart = now;
            holdItem = stack.getItem();
        }
        lastSeen = now;
        float progress = (now - holdStart) / (float) HOLD_MS;
        if (progress < 1F) {
            return progress;
        }
        armed = false;
        holdStart = 0L;
        ItemStack copy = stack.copy();
        minecraft.tell(() -> {
            if (minecraft.screen == screen) {
                GuideClient.lookup(copy, screen);
            }
        });
        return 1F;
    }

    // 每 tick 查、不在提示框里查：打开手册后提示框不画了，在手册里、空白处松开的 Ctrl 都看不见，下一次查阅得先按一下、松开、再按住
    @SubscribeEvent
    public static void onGuideLookupClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !armed && !Screen.hasControlDown()) {
            armed = true;
            holdStart = 0L;
        }
    }

    public static final class HintRenderer implements ClientTooltipComponent {

        private static final int RING_W = 12;
        private static final float RADIUS = 3.5F;
        private static final int SEGMENTS = 20;
        // 原版物品提示的底本来就是深紫，薄雾紫灰压得住
        private static final int IDLE_TEXT = GuideTheme.NAV_TEXT_DIM;

        private final float progress;
        private final FormattedCharSequence text;

        public HintRenderer(Hint hint) {
            this.progress = hint.progress();
            String key = Minecraft.ON_OSX ? "Cmd" : "Ctrl";
            this.text = Component.translatable("guide.essentialcraft5.lookup.hold", key).getVisualOrderText();
        }

        @Override
        public int getHeight() {
            return 10;
        }

        @Override
        public int getWidth(Font font) {
            return RING_W + font.width(text);
        }

        @Override
        public void renderText(Font font, int x, int y, Matrix4f matrix, MultiBufferSource.BufferSource buffer) {
            int color = progress > 0F ? GuideTheme.LINK : IDLE_TEXT;
            font.drawInBatch(text, x + RING_W, y, color, true, matrix, buffer, Font.DisplayMode.NORMAL, 0, 0xF000F0);
        }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
            float cx = x + 4.5F;
            float cy = y + 3.5F;
            BufferBuilder buffer = Shapes.begin(graphics);
            Matrix4f matrix = graphics.pose().last().pose();
            ring(buffer, matrix, cx, cy, 1F, GuideTheme.RING_TRACK);
            if (progress > 0F) {
                ring(buffer, matrix, cx, cy, Math.min(1F, progress), GuideTheme.FOCUS);
            }
            Shapes.end();
        }

        private static void ring(BufferBuilder buffer, Matrix4f matrix, float cx, float cy, float fraction, int argb) {
            int segments = Math.max(1, Math.round(SEGMENTS * fraction));
            double step = Math.PI * 2 * fraction / segments;
            double start = -Math.PI / 2;
            for (int i = 0; i < segments; i++) {
                double a = start + step * i;
                double b = a + step;
                Shapes.line(buffer, matrix, cx + (float) Math.cos(a) * RADIUS, cy + (float) Math.sin(a) * RADIUS,
                        cx + (float) Math.cos(b) * RADIUS, cy + (float) Math.sin(b) * RADIUS, 1.4F, argb);
            }
        }
    }
}
