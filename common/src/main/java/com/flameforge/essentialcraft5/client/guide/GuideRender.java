package com.flameforge.essentialcraft5.client.guide;

import com.flameforge.essentialcraft5.client.guide.GuideMarkup.Link;
import com.flameforge.essentialcraft5.client.guide.GuideTextLayout.Line;
import com.flameforge.essentialcraft5.client.guide.GuideTextLayout.Piece;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nullable;
import java.util.List;

// 悬停用上一帧的结果定样式、这一帧边画边记新结果：链接折行后好几段要一起变色，画第一段时还不知道鼠标压在第二段上；差一帧看不出来，省掉一整遍命中测试。
// 点击也用最近一帧记下的链接和物品，画的位置和点的位置不会对不上。
@OnlyIn(Dist.CLIENT)
final class GuideRender {

    GuiGraphics g;
    Font font;
    GuideMedia media;
    final GuideFrame frame = new GuideFrame();
    // 面板开合只裁剪、不平移，所以就是屏幕坐标
    int mouseX;
    int mouseY;
    boolean mouseActive;
    boolean mouseDown;
    int clipTop;
    int clipBottom;
    float alpha = 1f;
    long now;
    float time;
    GuideArcs arcs;

    @Nullable
    Link hoverLink;
    @Nullable
    Link nextHoverLink;
    // 要在 drawManaged 之外画原版 tooltip
    ItemStack hoverStack = ItemStack.EMPTY;
    List<Component> hoverLines = List.of();

    void beginFrame() {
        hoverLink = nextHoverLink;
        nextHoverLink = null;
        hoverStack = ItemStack.EMPTY;
        hoverLines = List.of();
    }

    int text(int argb) {
        return GuideTheme.textAlpha(argb, alpha);
    }

    int fill(int argb) {
        return GuideTheme.fade(argb, alpha);
    }

    boolean over(int x, int y, int w, int h) {
        return mouseActive && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h
                && mouseY >= clipTop && mouseY < clipBottom;
    }

    boolean visible(int y, int h) {
        return y + h > clipTop && y < clipBottom;
    }

    // 图标、模型没有透明度可调：换篇淡入时文字从 25% 慢慢浮现，图标一上来就是实心的，像先于正文蹦出来，所以淡到八成再出现（约 60ms）。
    boolean solidReady() {
        return alpha >= 0.8f;
    }

    GuideFrame figureFrame() {
        GuideFrame f = frame;
        f.begin(g, font, mouseX, mouseY, now, time);
        f.alpha = alpha;
        f.interactive = mouseActive;
        f.clipTop = clipTop;
        f.clipBottom = clipBottom;
        return f;
    }

    void collectHotspots(GuideFrame f) {
        List<GuideFrame.Hotspot> spots = f.hotspots();
        for (int i = spots.size() - 1; i >= 0; i--) {
            GuideFrame.Hotspot spot = spots.get(i);
            if (spot.contains(mouseX, mouseY)) {
                hoverStack = spot.stack();
                hoverLines = spot.lines();
                return;
            }
        }
    }

    void line(Line line, int x, int y, boolean shadow) {
        for (Piece p : line.pieces) {
            int px = x + p.x;
            Link link = p.link;
            boolean live = link != null && link.isLive();
            if (link != null && over(px, y - 1, Math.max(1, p.w), GuideTheme.LINE_H)) {
                nextHoverLink = link;
                if (link.isItem()) {
                    hoverStack = link.stack;
                }
            }
            boolean hovered = live && link == hoverLink;
            g.drawString(font, hovered && p.hoverSeq != null ? p.hoverSeq : p.seq, px, y, text(0xFFFFFFFF), shadow);
            if (live) {
                if (hovered) {
                    g.fill(px, y + 9, px + p.w, y + 10, fill(GuideTheme.FOCUS));
                } else {
                    int under = link.isItem() ? GuideTheme.ITEM_LINK : GuideTheme.LINK;
                    GuideTheme.dotted(g, px, y + 9, p.w, fill(GuideTheme.withAlpha(under, 0x90)));
                }
            }
        }
    }

    int lines(Line[] lines, int x, int y, int lineH, boolean shadow) {
        for (Line l : lines) {
            if (visible(y, lineH)) {
                line(l, x, y, shadow);
            }
            y += lineH;
        }
        return y;
    }

    int linesCentered(Line[] lines, int x, int w, int y, int lineH, boolean shadow) {
        for (Line l : lines) {
            if (visible(y, lineH)) {
                line(l, x + (w - l.width) / 2, y, shadow);
            }
            y += lineH;
        }
        return y;
    }
}
