package com.flameforge.essentialcraft5.worldgen.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.registries.DeferredBlock;

import java.util.List;

// 拼件只从这里拿别的模块的方块、不 import 它们的注册类：模块副本里可能没有那个模块。
// 没注册时承重的退回石头、纯装饰的退回空气，结构照样能生成，测试用 isRegistered 跳过相关断言。
public final class HoannaStructureBlocks {

    public static final ResourceLocation VOID_STONE_ID = EssentialCraft5.id("void_stone");
    public static final ResourceLocation VOID_FENCE_ID = EssentialCraft5.id("void_fence");
    public static final ResourceLocation CONCRETE_ID = EssentialCraft5.id("concrete");
    public static final ResourceLocation ROOT_ID = EssentialCraft5.id("root");
    public static final ResourceLocation LEVITATOR_ID = EssentialCraft5.id("levitator");
    public static final ResourceLocation SPREADER_ID = EssentialCraft5.id("spreader");

    private static final DeferredBlock<Block> VOID_STONE = DeferredBlock.createBlock(VOID_STONE_ID);
    private static final DeferredBlock<Block> VOID_FENCE = DeferredBlock.createBlock(VOID_FENCE_ID);
    private static final DeferredBlock<Block> CONCRETE = DeferredBlock.createBlock(CONCRETE_ID);
    private static final DeferredBlock<Block> ROOT = DeferredBlock.createBlock(ROOT_ID);
    private static final DeferredBlock<Block> LEVITATOR = DeferredBlock.createBlock(LEVITATOR_ID);
    private static final DeferredBlock<Block> SPREADER = DeferredBlock.createBlock(SPREADER_ID);

    public static final List<ResourceLocation> ALL_IDS = List.of(VOID_STONE_ID, VOID_FENCE_ID, CONCRETE_ID, ROOT_ID, LEVITATOR_ID, SPREADER_ID);

    private HoannaStructureBlocks() {
    }

    public static BlockState voidStone() {
        return state(VOID_STONE, Blocks.STONE);
    }

    public static BlockState voidFence() {
        return state(VOID_FENCE, Blocks.STONE);
    }

    public static BlockState concrete() {
        return state(CONCRETE, Blocks.STONE);
    }

    public static BlockState root() {
        return state(ROOT, Blocks.AIR);
    }

    public static BlockState levitator() {
        return state(LEVITATOR, Blocks.AIR);
    }

    public static BlockState spreader() {
        return state(SPREADER, Blocks.AIR);
    }

    public static boolean isRegistered(ResourceLocation id) {
        return BuiltInRegistries.BLOCK.containsKey(id);
    }

    private static BlockState state(DeferredBlock<Block> block, Block fallback) {
        return (block.isBound() ? block.get() : fallback).defaultBlockState();
    }
}
