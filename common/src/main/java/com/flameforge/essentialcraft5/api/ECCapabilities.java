package com.flameforge.essentialcraft5.api;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.capabilities.ICapabilityProvider;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.function.BiFunction;

/**
 * 方块实体和物品的 MRU 分开两个能力，查方块实体时不会误拿到物品语义（isStorage 等）。
 * 查询返回 Optional；已移除的方块实体查不到任何能力，和 1.20.1 失效后的行为一致。
 */
public final class ECCapabilities {

    public static final BlockCapability<IMRUHandler, Direction> MRU =
            BlockCapability.createSided(EssentialCraft5.id("mru"), IMRUHandler.class);
    public static final EntityCapability<IMRUHandler, Void> MRU_ENTITY =
            EntityCapability.createVoid(EssentialCraft5.id("mru"), IMRUHandler.class);
    public static final ItemCapability<IMRUHandlerItem, Void> MRU_ITEM =
            ItemCapability.createVoid(EssentialCraft5.id("mru_item"), IMRUHandlerItem.class);
    public static final BlockCapability<IESPEHandler, Direction> ESPE =
            BlockCapability.createSided(EssentialCraft5.id("espe"), IESPEHandler.class);

    private ECCapabilities() {
    }

    public static void register(RegisterCapabilitiesEvent event) {
        for (BlockEntityType<?> type : BuiltInRegistries.BLOCK_ENTITY_TYPE) {
            if (isOurs(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type))) {
                block(event, MRU, type, ICapabilityHost::mruCapability);
                block(event, ESPE, type, ICapabilityHost::espeCapability);
                block(event, Capabilities.ItemHandler.BLOCK, type, ICapabilityHost::itemCapability);
                block(event, Capabilities.FluidHandler.BLOCK, type, ICapabilityHost::fluidCapability);
                block(event, Capabilities.EnergyStorage.BLOCK, type, ICapabilityHost::energyCapability);
            }
        }
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (isOurs(BuiltInRegistries.ENTITY_TYPE.getKey(type))) {
                ICapabilityProvider<Entity, Void, IMRUHandler> provider =
                        (entity, context) -> entity instanceof ICapabilityHost host ? host.mruCapability(null) : null;
                event.registerEntity(MRU_ENTITY, type, provider);
            }
        }
        for (Item item : BuiltInRegistries.ITEM) {
            if (item instanceof IMRUItemProvider mruItem) {
                event.registerItem(MRU_ITEM, (stack, context) -> mruItem.createMRUHandler(stack), item);
            }
        }
    }

    private static boolean isOurs(@Nullable ResourceLocation id) {
        return id != null && EssentialCraft5.MODID.equals(id.getNamespace());
    }

    private static <T> void block(RegisterCapabilitiesEvent event, BlockCapability<T, Direction> capability,
                                  BlockEntityType<?> type, BiFunction<ICapabilityHost, Direction, T> getter) {
        ICapabilityProvider<BlockEntity, Direction, T> provider = (be, side) ->
                be instanceof ICapabilityHost host && !be.isRemoved() ? getter.apply(host, side) : null;
        event.registerBlockEntity(capability, type, provider);
    }

    public static Optional<IMRUHandlerItem> mruItem(ItemStack stack) {
        return stack.isEmpty() ? Optional.empty() : Optional.ofNullable(stack.getCapability(MRU_ITEM));
    }

    public static Optional<IMRUHandler> mru(@Nullable BlockEntity be) {
        return mru(be, null);
    }

    public static Optional<IMRUHandler> mru(@Nullable BlockEntity be, @Nullable Direction side) {
        return fromBlock(MRU, ICapabilityHost::mruCapability, be, side);
    }

    public static Optional<IMRUHandler> mru(Level level, BlockPos pos, @Nullable Direction side) {
        return Optional.ofNullable(level.getCapability(MRU, pos, side));
    }

    public static Optional<IMRUHandler> mru(@Nullable Entity entity) {
        return entity == null || entity.isRemoved() ? Optional.empty() : Optional.ofNullable(entity.getCapability(MRU_ENTITY));
    }

    public static Optional<IESPEHandler> espe(@Nullable BlockEntity be) {
        return espe(be, null);
    }

    public static Optional<IESPEHandler> espe(@Nullable BlockEntity be, @Nullable Direction side) {
        return fromBlock(ESPE, ICapabilityHost::espeCapability, be, side);
    }

    public static Optional<IESPEHandler> espe(Level level, BlockPos pos, @Nullable Direction side) {
        return Optional.ofNullable(level.getCapability(ESPE, pos, side));
    }

    public static Optional<IItemHandler> items(@Nullable BlockEntity be) {
        return items(be, null);
    }

    public static Optional<IItemHandler> items(@Nullable BlockEntity be, @Nullable Direction side) {
        return fromBlock(Capabilities.ItemHandler.BLOCK, ICapabilityHost::itemCapability, be, side);
    }

    public static Optional<IItemHandler> items(Level level, BlockPos pos, @Nullable Direction side) {
        return Optional.ofNullable(level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side));
    }

    public static Optional<IItemHandler> items(ItemStack stack) {
        return stack.isEmpty() ? Optional.empty() : Optional.ofNullable(stack.getCapability(Capabilities.ItemHandler.ITEM));
    }

    public static Optional<IFluidHandler> fluids(@Nullable BlockEntity be, @Nullable Direction side) {
        return fromBlock(Capabilities.FluidHandler.BLOCK, ICapabilityHost::fluidCapability, be, side);
    }

    public static Optional<IEnergyStorage> energy(@Nullable BlockEntity be, @Nullable Direction side) {
        return fromBlock(Capabilities.EnergyStorage.BLOCK, ICapabilityHost::energyCapability, be, side);
    }

    public static Optional<IEnergyStorage> energy(Level level, BlockPos pos, @Nullable Direction side) {
        return Optional.ofNullable(level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, side));
    }

    /** 玩家数据附件，两端的玩家都有 */
    public static Optional<IPlayerData> playerData(@Nullable Player player) {
        return player == null ? Optional.empty() : Optional.ofNullable(PlayerDataEvents.get(player));
    }

    // 有世界时走 NeoForge 的查询，别的模组给本模组方块挂的能力也算；测试里单独 new 的方块实体还没进世界，直接问它自己
    private static <T> Optional<T> fromBlock(BlockCapability<T, Direction> capability,
                                             BiFunction<ICapabilityHost, Direction, T> own,
                                             @Nullable BlockEntity be, @Nullable Direction side) {
        if (be == null || be.isRemoved()) {
            return Optional.empty();
        }
        Level level = be.getLevel();
        if (level != null) {
            return Optional.ofNullable(level.getCapability(capability, be.getBlockPos(), be.getBlockState(), be, side));
        }
        return be instanceof ICapabilityHost host ? Optional.ofNullable(own.apply(host, side)) : Optional.empty();
    }
}
