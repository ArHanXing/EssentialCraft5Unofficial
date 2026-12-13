package com.flameforge.essentialcraft5.client.guide;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

// 一个界面只有一个实例，每帧 begin 重置一次，渲染路径上不新建对象
// 面板全程不平移，dx / dy 恒为 0，留给以后要平移的图元
public final class GuideFrame {

    public record Hotspot(int x, int y, int width, int height, ItemStack stack, List<Component> lines, @Nullable String entry) {

        public boolean contains(double mouseX, double mouseY) {
            return GuideTheme.hit(mouseX, mouseY, x, y, width, height);
        }
    }

    public GuiGraphics g;
    public Font font;
    public int mouseX;
    public int mouseY;
    public long now;
    public float time;
    public float alpha = 1F;
    public int dx;
    public int dy;

    // 展示厅截图用，平时是 null，每格只多一次判空
    @Nullable
    static volatile Item showroomProbe;
    static volatile int showroomProbeX = -1;
    static volatile int showroomProbeY = -1;
    public boolean interactive;
    // 鼠标压在这张图上时才轮换：配方图在阅读栏正中间，平时每秒跳一下也是常驻动画
    public boolean cycling;
    public int clipTop = Integer.MIN_VALUE;
    public int clipBottom = Integer.MAX_VALUE;
    private final List<Hotspot> hotspots = new ArrayList<>();
    public static final ItemStack[] NONE = new ItemStack[0];
    // 只读、渲染时共用：每帧给每个格子 new 一个太浪费
    private static final Map<Block, ItemStack> BLOCK_STACKS = new IdentityHashMap<>();

    public GuideFrame(GuiGraphics g, Font font, int mouseX, int mouseY, long now, float time) {
        begin(g, font, mouseX, mouseY, now, time);
    }

    GuideFrame() {
    }

    public void begin(GuiGraphics g, Font font, int mouseX, int mouseY, long now, float time) {
        this.g = g;
        this.font = font;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        this.now = now;
        this.time = time;
        this.alpha = 1F;
        this.dx = 0;
        this.dy = 0;
        this.clipTop = Integer.MIN_VALUE;
        this.clipBottom = Integer.MAX_VALUE;
        this.cycling = false;
        this.hotspots.clear();
    }

    public List<Hotspot> hotspots() {
        return hotspots;
    }

    public boolean hovered(int x, int y, int width, int height) {
        return interactive && mouseY >= clipTop && mouseY < clipBottom
                && GuideTheme.hit(mouseX - dx, mouseY - dy, x, y, width, height);
    }

    public void hotspot(int x, int y, int width, int height, ItemStack stack, List<Component> lines) {
        hotspots.add(new Hotspot(x + dx, y + dy, width, height, stack, lines, null));
    }

    public void entryHotspot(int x, int y, int width, int height, String entry) {
        hotspots.add(new Hotspot(x + dx, y + dy, width, height, ItemStack.EMPTY, List.of(), entry));
    }

    public ItemStack cycle(ItemStack[] options) {
        if (options.length == 0) {
            return ItemStack.EMPTY;
        }
        return options[cycleIndex(options.length)];
    }

    public int cycleIndex(int length) {
        return cycling ? (int) ((now / 1000L) % length) : 0;
    }

    public void slot(ItemStack[] options, int x, int y) {
        slot(cycle(options), options.length, x, y);
    }

    public void slot(ItemStack stack, int x, int y) {
        slot(stack, stack.isEmpty() ? 0 : 1, x, y);
    }

    private void slot(ItemStack stack, int options, int x, int y) {
        boolean hover = !stack.isEmpty() && hovered(x, y, 18, 18);
        GuideTheme.slot(g, x, y, hover ? 1F : 0F, alpha);
        if (stack.isEmpty()) {
            return;
        }
        g.renderItem(stack, x + 1, y + 1);
        g.renderItemDecorations(font, stack, x + 1, y + 1);
        if (options > 1) {
            GuideTheme.slotAlternatives(g, x, y, alpha);
        }
        Item probe = showroomProbe;
        if (probe != null && showroomProbeX < 0 && stack.getItem() == probe && y + dy >= clipTop && y + dy + 18 <= clipBottom) {
            showroomProbeY = y + dy + 9;
            showroomProbeX = x + dx + 9;
        }
        if (hover) {
            List<Component> lines = options > 1
                    ? List.of(Component.translatable("guide.essentialcraft5.recipe.alternatives", options))
                    : List.of();
            hotspot(x, y, 18, 18, stack, lines);
        }
    }

    public void blockIcon(Block block, int x, int y) {
        if (block.asItem() != Items.AIR) {
            g.renderItem(BLOCK_STACKS.computeIfAbsent(block, ItemStack::new), x, y);
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        BlockState state = block.defaultBlockState();
        TextureAtlasSprite sprite = minecraft.getBlockRenderer().getBlockModel(state).getParticleIcon(ModelData.EMPTY);
        BlockPos pos = minecraft.player != null ? minecraft.player.blockPosition() : BlockPos.ZERO;
        int tint = minecraft.level != null ? minecraft.getBlockColors().getColor(state, minecraft.level, pos, 0) : -1;
        float r = tint == -1 ? 1F : ((tint >> 16) & 0xFF) / 255F;
        float gr = tint == -1 ? 1F : ((tint >> 8) & 0xFF) / 255F;
        float b = tint == -1 ? 1F : (tint & 0xFF) / 255F;
        g.setColor(r, gr, b, 1F);
        g.blit(x, y, 0, 16, 16, sprite);
        g.setColor(1F, 1F, 1F, 1F);
    }

    public void smallItem(ItemStack stack, int x, int y, float scale) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0F);
        g.pose().scale(scale, scale, 1F);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    public void smallBlock(Block block, int x, int y, float scale) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0F);
        g.pose().scale(scale, scale, 1F);
        blockIcon(block, 0, 0);
        g.pose().popPose();
    }

    public int text(int argb) {
        return GuideTheme.textAlpha(argb, alpha);
    }

    public int fill(int argb) {
        return GuideTheme.fade(argb, alpha);
    }
}
