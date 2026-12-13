package com.flameforge.essentialcraft5.block.hoanna;

import com.flameforge.essentialcraft5.client.HoannaResourcesClient;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvents;
import com.flameforge.essentialcraft5.loot.condition.HoannaLootConditions;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECHoannaMaterials;
import com.flameforge.essentialcraft5.registry.ECHoannaResources;
import com.flameforge.essentialcraft5.util.ECItemEntities;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.registries.Registries;

import java.util.ArrayList;
import java.util.List;

// 收取的判定和战利品条件 night_or_darkness 共用 HoannaLootConditions.isNightOrDarkness，两边口径才一致。
// 回长默认值约一夜长回，算法见 ECHoannaResources.Config；只改这一格自己的状态，移栽到别的群系不回长。
// facing、waterlogged、ripe 三个状态属性是预先定下的，世界生成放 ripe = true。
public class UmbralClusterBlock extends HoannaClusterBlock {

    public static final BooleanProperty RIPE = BooleanProperty.create("ripe");
    public static final int HEIGHT = 7;
    public static final int INSET = 3;

    public UmbralClusterBlock(Properties properties) {
        super(HEIGHT, INSET, properties);
        registerDefaultState(defaultBlockState().setValue(RIPE, true));
    }

    public static int harvestCount(ServerLevel level, RandomSource random) {
        if (HoannaLootConditions.isNightOrDarkness(level)) {
            return 1 + random.nextInt(2);
        }
        return random.nextDouble() < ECHoannaResources.Config.umbralDayChance() ? 1 : 0;
    }

    public static boolean canRegrow(ServerLevel level, BlockPos pos) {
        return ECHoanna.isHoanna(level)
                && ECHoannaResources.inBiome(level, pos, ECHoanna.SHADOW_CORRUPTION)
                && (HoannaLootConditions.isNight(level.getDayTime()) || HoannaEvents.isActive(level, HoannaEvent.DARKNESS));
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        tryRegrow(state, level, pos, random.nextFloat());
    }

    public static boolean tryRegrow(BlockState state, ServerLevel level, BlockPos pos, float roll) {
        if (state.getValue(RIPE) || roll >= ECHoannaResources.Config.umbralRegrowChance() || !canRegrow(level, pos)) {
            return false;
        }
        level.setBlock(pos, state.setValue(RIPE, true), Block.UPDATE_CLIENTS);
        level.playSound(null, pos, ECHoannaResources.UMBRAL_REGROW.get(), SoundSource.BLOCKS, 0.3F, 1F);
        return true;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!state.getValue(RIPE)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!ECProtection.isRealPlayer(player)) {
            return InteractionResult.PASS;
        }
        ServerLevel server = (ServerLevel) level;
        level.setBlock(pos, state.setValue(RIPE, false), Block.UPDATE_CLIENTS);
        int count = harvestCount(server, server.random);
        if (count > 0) {
            ECItemEntities.giveOrDrop((ServerPlayer) player, new ItemStack(ECHoannaMaterials.UMBRAL_CRYSTAL.get(), count));
        }
        level.playSound(null, pos, ECHoannaResources.UMBRAL_HARVEST.get(), SoundSource.BLOCKS, 0.8F, 1F);
        return InteractionResult.CONSUME;
    }

    // 白天的几率读配置，战利品表里写不了，所以不精准时成熟簇在这里另按 harvestCount 掉影晶；爆炸、活塞推碎也走这里
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = super.getDrops(state, params);
        ItemStack tool = params.getOptionalParameter(LootContextParams.TOOL);
        boolean silk = tool != null && EnchantmentHelper.getItemEnchantmentLevel(
                params.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SILK_TOUCH), tool) > 0;
        if (silk || !state.getValue(RIPE)) {
            return drops;
        }
        ServerLevel level = params.getLevel();
        int count = harvestCount(level, level.random);
        if (count <= 0) {
            return drops;
        }
        List<ItemStack> result = new ArrayList<>(drops);
        result.add(new ItemStack(ECHoannaMaterials.UMBRAL_CRYSTAL.get(), count));
        return result;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(RIPE)) {
            HoannaResourcesClient.umbralDust(level, pos, random);
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(RIPE);
    }
}
