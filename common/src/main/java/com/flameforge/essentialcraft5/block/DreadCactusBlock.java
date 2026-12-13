package com.flameforge.essentialcraft5.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.neoforged.neoforge.common.util.TriState;
import org.jetbrains.annotations.Nullable;

// 中毒只在没有中毒或剩不到 REFRESH_BELOW 刻时才加：原作每刻都加，站在旁边每秒给客户端发 20 个效果包。
// 要覆盖 canSustainPlant 和两个寻路钩子：原版只认脚下是原版仙人掌或沙子、寻路只认 Blocks.CACTUS，不覆盖叠不上去，宠物和怪也会贴着走。
// 创造模式的无敌不在 isInvulnerableTo 里，要单独判 abilities.invulnerable。
public class DreadCactusBlock extends CactusBlock {

    public static final int REFRESH_BELOW = 20;
    // 同原作：100 刻、中毒 I
    public static final int POISON_TICKS = 100;

    public DreadCactusBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        super.entityInside(state, level, pos, entity);
        if (level.isClientSide || !(entity instanceof LivingEntity living) || !living.isAlive()) {
            return;
        }
        if (living instanceof Player player && (player.getAbilities().invulnerable || player.isSpectator())) {
            return;
        }
        if (living.isInvulnerableTo(level.damageSources().magic())) {
            return;
        }
        MobEffectInstance current = living.getEffect(MobEffects.POISON);
        if (current == null || current.getDuration() < REFRESH_BELOW) {
            living.addEffect(new MobEffectInstance(MobEffects.POISON, POISON_TICKS, 0));
        }
    }

    @Override
    public TriState canSustainPlant(BlockState state, BlockGetter level, BlockPos soilPosition, Direction facing, BlockState plant) {
        if (facing == Direction.UP && plant.is(this)) {
            // 给了 TRUE 原版就不再查头顶有没有液体，这里自己补上
            return level.getBlockState(soilPosition.above(2)).liquid() ? TriState.FALSE : TriState.TRUE;
        }
        return super.canSustainPlant(state, level, soilPosition, facing, plant);
    }

    @Override
    public PathType getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable Mob mob) {
        return PathType.DAMAGE_OTHER;
    }

    @Override
    public PathType getAdjacentBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable Mob mob, PathType originalType) {
        return PathType.DANGER_OTHER;
    }
}
