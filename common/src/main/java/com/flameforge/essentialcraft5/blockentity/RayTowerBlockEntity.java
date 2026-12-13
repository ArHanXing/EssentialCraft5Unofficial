package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.RayTowerMenu;
import com.flameforge.essentialcraft5.registry.ECGenerators;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.ForgeConfigSpec;
import org.jetbrains.annotations.Nullable;

// 原作上半格的 TileRayTower 是个没用的空壳，这里上半格不建方块实体；绑定宝石点上半格时绑到下半格
public class RayTowerBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ForgeConfigSpec.IntValue maxMRU;

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.push("ray_tower");
            maxMRU = builder.defineInRange("max_mru", ECConfig.DEVICE_MAX_MRU, 1, Integer.MAX_VALUE);
            builder.pop();
        }
    }

    public static final int SLOT_GEM = 0;

    public RayTowerBlockEntity(BlockPos pos, BlockState state) {
        super(ECGenerators.RAY_TOWER_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), 1);
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        return defaultSlotRule(slot, stack);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    /** 顶上的水晶浮在 y+2 左右，渲染范围要把上面两格包进来，否则抬头看时水晶会被裁掉 */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).expandTowards(0D, 2D, 0D);
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new RayTowerMenu(id, inventory, this);
    }
}
