package com.flameforge.essentialcraft5.shim.core.trinkets;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

import dev.emi.trinkets.SurvivalTrinketSlot;
import dev.emi.trinkets.TrinketsMain;
import dev.emi.trinkets.api.LivingEntityTrinketComponent;
import dev.emi.trinkets.api.TrinketComponent;
import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketItem;
import dev.emi.trinkets.api.TrinketsApi;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class TrinketSeal {
    public interface ApiHook {}
    public interface SlotHook {}
    public interface AccessHook {}
    public interface InventoryHook {}
    public interface ItemHook {}
    public interface DeathHook {}
    public interface CommandHook {}
    public interface RenderHook {}

    public interface ViewHolder {
        SealedTrinketView ec5$sealedView();
    }

    private record Rules(Predicate<LivingEntity> sealed, Predicate<ItemStack> exempt, Consumer<ServerPlayer> reconcile) {
    }

    private static volatile Rules rules;
    private static final ThreadLocal<RealSlots> REAL = new ThreadLocal<>();

    private TrinketSeal() {
    }

    public static void install(Predicate<LivingEntity> sealed, Predicate<ItemStack> exempt, Consumer<ServerPlayer> reconcile) {
        rules = new Rules(sealed, exempt, reconcile);
    }

    public static List<String> missingHooks() {
        List<String> missing = new ArrayList<>();
        check(missing, ApiHook.class, TrinketsApi.class);
        check(missing, ViewHolder.class, LivingEntityTrinketComponent.class);
        check(missing, SlotHook.class, SurvivalTrinketSlot.class);
        check(missing, AccessHook.class, Slot.class);
        check(missing, InventoryHook.class, TrinketInventory.class);
        check(missing, ItemHook.class, TrinketItem.class);
        check(missing, DeathHook.class, LivingEntity.class);
        check(missing, CommandHook.class, TrinketsMain.class);
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) {
            check(missing, RenderHook.class, dev.emi.trinkets.TrinketFeatureRenderer.class);
        }
        return List.copyOf(missing);
    }

    private static void check(List<String> missing, Class<?> hook, Class<?> target) {
        if (!hook.isAssignableFrom(target)) {
            missing.add(hook.getSimpleName() + " (" + target.getName() + ")");
        }
    }

    public static boolean isSealed(LivingEntity entity) {
        Rules current = rules;
        return current != null && current.sealed().test(entity);
    }

    static boolean visible(ItemStack stack) {
        Rules current = rules;
        return stack.isEmpty() || current == null || current.exempt().test(stack);
    }

    static void reconcile(LivingEntity wearer) {
        Rules current = rules;
        if (current != null && wearer instanceof ServerPlayer player && current.sealed().test(player)) {
            current.reconcile().accept(player);
        }
    }

    public static TrinketComponent masked(TrinketComponent component) {
        if (component instanceof SealedTrinketView) {
            return component;
        }
        return component instanceof ViewHolder holder ? holder.ec5$sealedView() : new SealedTrinketView(component);
    }

    public static boolean seesReal(LivingEntity entity) {
        for (RealSlots scope = REAL.get(); scope != null; scope = scope.previous()) {
            if (entity == scope.first() || entity == scope.second()) {
                return true;
            }
        }
        return false;
    }

    // 掉落和复制可能引起其他实体的事件，豁免只限于当前这对实体。
    public static RealSlots realSlots(LivingEntity first, LivingEntity second) {
        RealSlots scope = new RealSlots(first, second, REAL.get());
        REAL.set(scope);
        return scope;
    }

    public record RealSlots(LivingEntity first, LivingEntity second, RealSlots previous) implements AutoCloseable {
        @Override
        public void close() {
            if (previous == null) {
                REAL.remove();
            } else {
                REAL.set(previous);
            }
        }
    }
}
