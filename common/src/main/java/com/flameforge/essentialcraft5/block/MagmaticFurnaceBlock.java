package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.MagmaticFurnaceBlockEntity;
import com.flameforge.essentialcraft5.registry.ECMagmatic;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.MapColor;

// 原作 onBlockAdded 把类型号当朝向号加进 meta，非玩家放置时会把档位改成强化级；
// 这里档位就是方块本身，朝向单独一个属性，没有这个问题。
public class MagmaticFurnaceBlock extends MachineBlock<MagmaticFurnaceBlockEntity> {

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    // 速度倍率照原作 meta / 4 + 1；贴图照原作 blockstates/furnacemagic.json
    public enum Tier {
        FORTIFIED(1, MapColor.STONE, "block/fortifiedstone", "block/furnace_fortified"),
        MAGIC(2, MapColor.COLOR_PURPLE, "block/magicplatingblock", "block/furnace_magic"),
        PALE(3, MapColor.LAPIS, "block/paleplatingblock", "block/furnace_pale"),
        // 虚空板只出海纳尔遗迹的箱子；每道工序 400 / 4 = 100 tick
        VOID(4, MapColor.COLOR_BLACK, "block/voidstone", "block/furnace_void");

        private final int speed;
        private final MapColor mapColor;
        private final String sideTexture;
        private final String frontTexture;

        Tier(int speed, MapColor mapColor, String sideTexture, String frontTexture) {
            this.speed = speed;
            this.mapColor = mapColor;
            this.sideTexture = sideTexture;
            this.frontTexture = frontTexture;
        }

        /** 每道工序的时间 = 配置的 tick 数 ÷ 这个数（整数除法） */
        public int speed() {
            return speed;
        }

        public MapColor mapColor() {
            return mapColor;
        }

        public String sideTexture() {
            return sideTexture;
        }

        public String frontTexture() {
            return frontTexture;
        }
    }

    private final Tier tier;

    public MagmaticFurnaceBlock(Properties properties, Tier tier) {
        super(properties, false);
        this.tier = tier;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public Tier tier() {
        return tier;
    }

    @Override
    protected BlockEntityType<MagmaticFurnaceBlockEntity> blockEntityType() {
        return ECMagmatic.MAGMATIC_FURNACE_BE.get();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @SuppressWarnings("deprecation")
    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @SuppressWarnings("deprecation")
    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}
