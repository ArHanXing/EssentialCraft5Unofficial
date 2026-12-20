package com.flameforge.essentialcraft5.shim.core.interaction;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.flameforge.essentialcraft5.shim.common.EffectCure;
import com.flameforge.essentialcraft5.shim.common.PortingLibCures;
import com.flameforge.essentialcraft5.shim.event.ItemAttributeModifierEvent;
import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerInteractEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;

// 方块交互可以嵌套，内层取消或抛异常时也要还原外层的判定。
public final class InteractionFrame implements AutoCloseable {
    private static final ThreadLocal<InteractionFrame> CURRENT = new ThreadLocal<>();

    private final InteractionFrame previous;
    private final Player player;
    private final BlockPos pos;
    private PlayerInteractEvent.BlockInteraction click;

    public InteractionFrame(Player player, BlockPos pos) {
        this.previous = CURRENT.get();
        this.player = player;
        this.pos = pos.immutable();
        CURRENT.set(this);
    }

    @Override
    public void close() {
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }

    public static void remember(PlayerInteractEvent.BlockInteraction event) {
        InteractionFrame frame = CURRENT.get();
        if (frame != null && frame.player == event.getEntity() && frame.pos.equals(event.getPos())) {
            frame.click = event;
        }
    }

    public static boolean useBlock() {
        InteractionFrame frame = CURRENT.get();
        return frame == null || frame.click == null || !frame.click.getUseBlock().isFalse();
    }

    public static InteractionResult useFirst(ItemStack stack, UseOnContext context) {
        if (stack.isEmpty()) {
            return InteractionResult.PASS;
        }
        Player player = context.getPlayer();
        if (player != null && !player.getAbilities().mayBuild
                && !stack.canPlaceOnBlockInAdventureMode(new BlockInWorld(context.getLevel(), context.getClickedPos(), false))) {
            return InteractionResult.PASS;
        }
        Item item = stack.getItem();
        InteractionResult result = item.onItemUseFirst(stack, context);
        if (player != null && result.indicateItemUse()) {
            player.awardStat(Stats.ITEM_USED.get(item));
        }
        return result;
    }

    public static boolean secondaryUse(boolean vanilla) {
        InteractionFrame frame = CURRENT.get();
        if (frame == null || !(frame.click instanceof PlayerInteractEvent.RightClickBlock click)) {
            return vanilla;
        }
        if (!click.getUseBlock().isDefault()) {
            return click.getUseBlock().isFalse();
        }
        return vanilla && !(frame.bypasses(frame.player.getMainHandItem()) && frame.bypasses(frame.player.getOffhandItem()));
    }

    private boolean bypasses(ItemStack stack) {
        return stack.isEmpty() || stack.getItem().doesSneakBypassUse(stack, player.level(), pos, player);
    }

    public static boolean skipItem(boolean vanilla) {
        InteractionFrame frame = CURRENT.get();
        if (frame == null || frame.click == null) {
            return vanilla;
        }
        return frame.click.getUseItem().isDefault() ? vanilla : frame.click.getUseItem().isFalse();
    }

    public static ItemAttributeModifiers attributes(ItemStack stack) {
        ItemAttributeModifiers base = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        if (base.modifiers().isEmpty()) {
            base = stack.getItem().getDefaultAttributeModifiers(stack);
        }
        return ItemAttributeModifierEvent.apply(stack, base);
    }

    public static boolean cure(LivingEntity entity, EffectCure cure) {
        if (entity.level().isClientSide) {
            return false;
        }
        if (PortingLibCures.isLoaded()) {
            return PortingLibCures.remove(entity, cure);
        }
        boolean changed = false;
        Set<EffectCure> cures = new LinkedHashSet<>();
        for (MobEffectInstance active : List.copyOf(entity.getActiveEffects())) {
            cures.clear();
            active.getEffect().value().ec5$fillEffectCures(cures, active);
            if (cures.contains(cure)) {
                changed |= entity.removeEffect(active.getEffect());
            }
        }
        return changed;
    }
}
