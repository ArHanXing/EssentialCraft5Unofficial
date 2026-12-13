package com.flameforge.essentialcraft5.gametest.bridge;

import com.flameforge.essentialcraft5.shim.common.util.BlockCapture;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

@GameTestHolder(ShimLoading.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BlockRollbackTests {
    private BlockRollbackTests() {
    }

    @GameTest(template = "empty")
    public static void dropsResumeAfterRollback(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 3));
        AABB box = new AABB(pos).inflate(1.0);
        BlockCapture capture = BlockCapture.of(level);
        boolean previous = capture.restoringBlockSnapshots;
        try {
            capture.restoringBlockSnapshots = true;
            drop(level, pos);
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, box).isEmpty(), "回滚时掉出了物品");
            helper.assertTrue(level.getEntitiesOfClass(ExperienceOrb.class, box).isEmpty(), "回滚时掉出了经验");
        } finally {
            capture.restoringBlockSnapshots = previous;
        }
        drop(level, pos);
        int count = level.getEntitiesOfClass(ItemEntity.class, box).stream()
                .mapToInt(item -> item.getItem().getCount()).sum();
        helper.assertTrue(count == 2, "正常掉落和定向掉落应各一次");
        helper.assertTrue(!level.getEntitiesOfClass(ExperienceOrb.class, box).isEmpty(), "回滚结束后未恢复经验掉落");
        helper.succeed();
    }

    private static void drop(ServerLevel level, BlockPos pos) {
        Block.popResource(level, pos, new ItemStack(Items.REDSTONE));
        Block.popResourceFromFace(level, pos, Direction.UP, new ItemStack(Items.REDSTONE));
        Blocks.DIAMOND_ORE.defaultBlockState().spawnAfterBreak(level, pos, new ItemStack(Items.DIAMOND_PICKAXE), true);
    }
}
