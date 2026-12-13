package com.flameforge.essentialcraft5.shim.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.flameforge.essentialcraft5.mixin.client.ContainerScreenAccessor;
import com.flameforge.essentialcraft5.shim.client.event.InputEvent;
import com.flameforge.essentialcraft5.shim.client.event.RenderTooltipEvent;
import com.flameforge.essentialcraft5.shim.common.extensions.IItemExtension;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.mojang.datafixers.util.Either;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;

public final class ClientHooks {
    private static final ThreadLocal<ItemStack> TOOLTIP = new ThreadLocal<>();

    private ClientHooks() {
    }

    public static boolean onMouseScroll(MouseHandler mouse, double deltaX, double deltaY) {
        return ShimLoading.GAME_BUS.post(new InputEvent.MouseScrollingEvent(deltaX, deltaY)).isCanceled();
    }

    public static float getGuiFarPlane() {
        // 和 GameRenderer.render 设置的正交投影一致。
        return 21000F;
    }

    public static ContainerScreenAccessor container(AbstractContainerScreen<?> screen) {
        return (ContainerScreenAccessor) screen;
    }

    public static boolean contains(AbstractContainerScreen<?> screen, int x, int y) {
        ContainerScreenAccessor bounds = container(screen);
        int left = bounds.ec5$left();
        int top = bounds.ec5$top();
        return x >= left && x < left + bounds.ec5$width() && y >= top && y < top + bounds.ec5$height();
    }

    public static Font getTooltipFont(ItemStack stack, Font font) {
        return font;
    }

    public static void withTooltip(ItemStack stack, Runnable draw) {
        ItemStack previous = TOOLTIP.get();
        TOOLTIP.set(stack);
        try {
            draw.run();
        } finally {
            if (previous == null) {
                TOOLTIP.remove();
            } else {
                TOOLTIP.set(previous);
            }
        }
    }

    public static List<ClientTooltipComponent> itemTooltip(List<ClientTooltipComponent> original,
            List<? extends FormattedText> lines, Optional<TooltipComponent> image, int mouseX, int width, Font font) {
        ItemStack stack = TOOLTIP.get();
        if (stack == null || stack.isEmpty()) {
            return original;
        }
        return gather(stack, lines, image, mouseX, width, font, original);
    }

    public static List<ClientTooltipComponent> gatherTooltipComponents(ItemStack stack, List<? extends FormattedText> lines,
            Optional<TooltipComponent> image, int mouseX, int width, int height, Font font) {
        return gather(stack, lines, image, mouseX, width, font, null);
    }

    private static List<ClientTooltipComponent> gather(ItemStack stack, List<? extends FormattedText> lines,
            Optional<TooltipComponent> image, int mouseX, int width, Font font, List<ClientTooltipComponent> original) {
        List<Either<FormattedText, TooltipComponent>> parts = new ArrayList<>(lines.size() + 2);
        for (FormattedText line : lines) {
            parts.add(Either.left(line));
        }
        image.ifPresent(component -> parts.add(Math.min(1, parts.size()), Either.right(component)));
        int initial = parts.size();
        if (ShimLoading.GAME_BUS.post(new RenderTooltipEvent.GatherComponents(stack, parts)).isCanceled()) {
            return List.of();
        }

        int widest = 0;
        for (Either<FormattedText, TooltipComponent> part : parts) {
            if (part.left().isPresent()) {
                widest = Math.max(widest, font.width(part.left().get()));
            }
        }
        // 两边都放不下才折行。手册进度只在末尾加一项，没折行时保留别的渲染器已有的组件。
        boolean wrap = mouseX + 16 + widest > width && mouseX - 16 - widest < 4;
        boolean append = !wrap && original != null && unchangedPrefix(parts, lines, image);
        if (append && parts.size() == initial) {
            return original;
        }
        List<ClientTooltipComponent> result = append ? new ArrayList<>(original) : new ArrayList<>();
        int available = Math.max(1, mouseX > width / 2 ? mouseX - 20 : width - 16 - mouseX);
        for (int i = append ? initial : 0; i < parts.size(); i++) {
            Either<FormattedText, TooltipComponent> part = parts.get(i);
            if (part.right().isPresent()) {
                result.add(ClientTooltipComponent.create(part.right().get()));
            } else {
                FormattedText line = part.left().orElseThrow();
                if (wrap && !line.getString().isEmpty()) {
                    font.split(line, available).forEach(text -> result.add(ClientTooltipComponent.create(text)));
                } else {
                    result.add(ClientTooltipComponent.create(Language.getInstance().getVisualOrder(line)));
                }
            }
        }
        return result;
    }

    private static boolean unchangedPrefix(List<Either<FormattedText, TooltipComponent>> parts,
                                           List<? extends FormattedText> lines, Optional<TooltipComponent> image) {
        int index = Math.min(1, lines.size());
        if (parts.size() < lines.size() + (image.isPresent() ? 1 : 0)
                || image.isPresent() && parts.get(index).right().orElse(null) != image.get()) {
            return false;
        }
        for (int i = 0; i < lines.size(); i++) {
            int slot = image.isPresent() && i >= index ? i + 1 : i;
            if (parts.get(slot).left().orElse(null) != lines.get(i)) {
                return false;
            }
        }
        return true;
    }

    public static <T> HolderLookup.RegistryLookup<T> resolveLookup(ResourceKey<? extends Registry<T>> key) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection == null ? null : connection.registryAccess().lookup(key).orElse(null);
    }

    public static ResourceLocation getArmorTexture(LivingEntity entity, ItemStack stack, ArmorMaterial.Layer layer,
                                                    boolean inner, EquipmentSlot slot) {
        return ((IItemExtension) stack.getItem()).getArmorTexture(stack, entity, slot, layer, inner);
    }
}
