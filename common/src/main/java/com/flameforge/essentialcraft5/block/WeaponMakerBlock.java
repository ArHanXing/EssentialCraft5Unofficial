package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.WeaponMakerBlockEntity;
import com.flameforge.essentialcraft5.gun.GunType;
import com.flameforge.essentialcraft5.menu.WeaponMakerMenu;
import com.flameforge.essentialcraft5.registry.ECWeaponMaker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;

// 原作 BlockWeaponMaker 的 meta 0~3，每种枪一个方块。
// 不 tick：没有 MRU、不扫描，只在玩家点完成时干活；物品栏也不同步给附近的人，渲染用不到。
// 打开界面时额外写一个字节的枪种：客户端菜单的槽数必须和服务端一样，那一格刚被换掉时按方块认枪种会对不上。
// 原作 isOpaqueCube 为假，但 setLightOpacity(15) 又完全挡光，模型是整格，这里当普通实心方块。
public class WeaponMakerBlock extends MachineBlock<WeaponMakerBlockEntity> {

    private final GunType gunType;

    public WeaponMakerBlock(Properties properties, GunType gunType) {
        super(properties, false);
        this.gunType = gunType;
    }

    public GunType gunType() {
        return gunType;
    }

    @Override
    protected BlockEntityType<WeaponMakerBlockEntity> blockEntityType() {
        return ECWeaponMaker.WEAPON_MAKER_BE.get();
    }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return null;
    }

    @SuppressWarnings("deprecation")
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof WeaponMakerBlockEntity be) {
            NetworkHooks.openScreen(serverPlayer, be, buf -> WeaponMakerMenu.writeOpenData(buf, pos, be.gunType()));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
