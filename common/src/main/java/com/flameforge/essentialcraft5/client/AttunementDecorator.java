package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.gun.GunAttunement;
import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.item.attunement.AttunementFamily;
import com.flameforge.essentialcraft5.item.attunement.AttunementLook;
import com.mojang.logging.LogUtils;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.IItemDecorator;
import net.minecraftforge.client.event.RegisterItemDecorationsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import java.util.List;

// 放左上：左下有盔甲耐久条（y+13~14），右下有数量。步距 3，一般从 x+2 起；最高 5 阶的家族从 x+1 起，五颗正好落在 x+1 ~ x+15。
// 枪只画到 x+13，让开右边的热量条（x+14~15）；左边 x+0~1 是过载充能条。
// 装饰器在物品注册以后、标签加载以前登记，按家族标签取不到成员，所以注册名写死在 MEMBERS，画的时候再按标签确认。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class AttunementDecorator implements IItemDecorator {

    private static final Logger LOGGER = LogUtils.getLogger();

    public static final List<String> MEMBERS = List.of(
            "mhs_helmet", "mhs_chestplate", "mhs_leggings", "mhs_boots",
            "wind_helmet", "wind_chestplate", "wind_leggings", "wind_boots",
            "void_helmet", "void_chestplate", "void_leggings", "void_boots",
            "inquisitorium_helmet", "inquisitorium_chestplate", "inquisitorium_leggings", "inquisitorium_boots",
            "computer_helmet", "computer_chestplate", "computer_leggings", "computer_boots",
            "forged_elemental_sword", "verdict_blade",
            "pistol", "rifle", "sniper", "gatling");

    static final AttunementDecorator INSTANCE = new AttunementDecorator();

    private AttunementDecorator() {
    }

    @SubscribeEvent
    public static void registerAttunementDecorations(RegisterItemDecorationsEvent event) {
        for (String name : MEMBERS) {
            Item item = BuiltInRegistries.ITEM.get(EssentialCraft5.id(name));
            if (item == null || BuiltInRegistries.ITEM.getKey(item).getPath().equals("air")) {
                LOGGER.warn("[EC5] 同调阶位装饰器：找不到物品 {}:{}，这件不画阶位", EssentialCraft5.MODID, name);
                continue;
            }
            event.register(item, INSTANCE);
        }
    }

    @Override
    public boolean render(GuiGraphics graphics, Font font, ItemStack stack, int x, int y) {
        AttunementFamily family = AttunementFamily.of(stack);
        if (family == null) {
            return false;
        }
        int stage = Attunement.stage(stack);
        boolean gun = family.line() == AttunementFamily.Line.GUN;
        if (gun) {
            int max = GunAttunement.chargeMax(stack);
            int charge = GunAttunement.charge(stack);
            if (max > 0 && charge > 0) {
                chargeBar(graphics, x, y, Math.min(1D, charge / (double) max));
            }
        }
        if (stage <= 0) {
            return false;
        }
        int left = family.maxStage() >= 5 && !gun ? x + 1 : x + 2;
        boolean maxed = stage >= family.maxStage();
        int color = AttunementLook.stageColor(family, stage);
        int[] stops = AttunementLook.palette(family).gradient();
        for (int i = 0; i < stage; i++) {
            int c = maxed ? AttunementLook.sample(stops, stage <= 1 ? 1F : i / (float) (stage - 1)) : color;
            diamond(graphics, left + 3 * i, y + 1, 0xFF000000 | c);
        }
        return false;
    }

    private static void diamond(GuiGraphics graphics, int left, int top, int argb) {
        graphics.fill(RenderType.guiOverlay(), left + 1, top, left + 2, top + 3, argb);
        graphics.fill(RenderType.guiOverlay(), left, top + 1, left + 3, top + 2, argb);
    }

    // 和热量条同尺寸：底 14 高、条 13 高
    private static void chargeBar(GuiGraphics graphics, int x, int y, double ratio) {
        int top = (int) Math.round(13D - ratio * 13D);
        graphics.fill(RenderType.guiOverlay(), x, y, x + 2, y + 14, 0xFF000000);
        graphics.fill(RenderType.guiOverlay(), x, y, x + 1, y + 13, 0xFF333333);
        if (top < 13) {
            graphics.fill(RenderType.guiOverlay(), x, y + top, x + 1, y + 13, 0xFF000000 | (ratio >= 1D ? AttunementLook.MAGENTA : AttunementLook.VIOLET));
        }
    }
}
