package com.flameforge.essentialcraft5.block.hoanna;

import com.flameforge.essentialcraft5.hoanna.Radiation;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECHoannaResources;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 剂量加在 playerDestroy：原版在方块已经移走、这次挖掘算数之后才调它，破坏事件被领地保护取消时走不到这里；创造模式不走这条路。
// 剂量是这样特产的代价，所以只有真玩家亲手挖才掉东西：爆炸、机器钻头、假玩家弄掉的都不掉，精准采集也一样，
// 免得假玩家精准采集、搬回主世界再亲手挖，整条路都不吃剂量。活塞推不动它，不会一推就碎掉白白没了。
public class RadiantClusterBlock extends HoannaClusterBlock {

    // 照原版紫水晶簇
    public static final int HEIGHT = 7;
    public static final int INSET = 3;
    // 任何盔甲都至少吃一半剂量
    public static final float DOSE_FLOOR = 0.5F;

    public RadiantClusterBlock(Properties properties) {
        super(HEIGHT, INSET, properties);
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        Entity breaker = params.getOptionalParameter(LootContextParams.THIS_ENTITY);
        if (!ECProtection.isRealPlayer(breaker)) {
            return List.of();
        }
        return super.getDrops(state, params);
    }

    @Override
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity, ItemStack tool) {
        super.playerDestroy(level, player, pos, state, blockEntity, tool);
        if (!level.isClientSide && ECProtection.isRealPlayer(player) && ECHoanna.isHoanna(level)) {
            Radiation.addFloored(player, ECHoannaResources.Config.radiantMiningDose(), DOSE_FLOOR);
        }
    }
}
