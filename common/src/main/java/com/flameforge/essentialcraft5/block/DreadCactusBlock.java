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
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraftforge.common.IPlantable;
import org.jetbrains.annotations.Nullable;

// 中毒只在没有或剩不到 REFRESH_BELOW 刻时才加：原作每刻都加，站在旁边每秒给客户端发 20 个效果包。
// 创造模式的无敌不在 isInvulnerableTo 里（在 Player.hurt 里），所以另判 abilities.invulnerable。
// Forge 的 canSustainPlant 只对原版仙人掌认脚下的仙人掌，不覆盖的话第二格一更新就掉、世界生成的 block_column 放完就碎。
// 原版寻路只认 Blocks.CACTUS，不覆盖的话宠物和怪会贴着走、反复被扎；这里同原版，本格 DAMAGE_OTHER、旁边 DANGER_OTHER。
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
    public boolean canSustainPlant(BlockState state, BlockGetter level, BlockPos pos, Direction facing, IPlantable plantable) {
        if (facing == Direction.UP && plantable.getPlant(level, pos.relative(facing)).is(this)) {
            return true;
        }
        return super.canSustainPlant(state, level, pos, facing, plantable);
    }

    @Override
    public BlockPathTypes getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable Mob mob) {
        return BlockPathTypes.DAMAGE_OTHER;
    }

    @Override
    public BlockPathTypes getAdjacentBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable Mob mob, BlockPathTypes originalType) {
        return BlockPathTypes.DANGER_OTHER;
    }
}
