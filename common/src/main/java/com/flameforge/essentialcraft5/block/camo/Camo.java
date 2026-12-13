package com.flameforge.essentialcraft5.block.camo;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

// 两端都会加载（拟态方块的服务端分支调它），不许引用客户端类、不许加 @OnlyIn，否则专用服一加载拟态方块就崩；ModelProperty / ModelData 没有 @OnlyIn，两端都能加载。
// 要包伪装模型的方块在模块 init() 里调 registerCamoBlock（模型烘焙和方块颜色注册之前），登记过的不要再自己注册 BlockColor，会覆盖掉转发。
// 方块实体的 getModelData 返回 Camo.modelData(camo)，更新标签里也写 camo，客户端收到变化时调 clientChanged；改伪装只在服务端，变了才通知客户端。
// 不许被模仿的加进 mimic_blacklist 标签；花纹拟态登记时多传一个花纹模型 id，被模仿方块不是整格时花纹沿法线外推 OVERLAY_PUSH。
public final class Camo {

    public static final TagKey<Block> MIMIC_BLACKLIST = TagKey.create(Registries.BLOCK, EssentialCraft5.id("mimic_blacklist"));

    // 不带校验谓词：ModelData.Builder.with 校验不过会抛异常，黑名单是数据包标签、重载后可能变，
    // 在区块渲染线程上抛异常不值得，校验放在服务端改伪装时做
    public static final ModelProperty<BlockState> CAMO_STATE = new ModelProperty<>();

    // 模组构造阶段登记，客户端烘焙模型、注册方块颜色时才读
    private static final List<Entry> CAMO_BLOCKS = new ArrayList<>();

    private record Entry(Supplier<? extends Block> block, @Nullable ResourceLocation overlay) {
    }

    private Camo() {
    }

    // 有方块实体的不能当伪装：它的模型数据、渲染器都拿不到。两端结果一样，标签随数据包同步到客户端
    public static boolean isValid(@Nullable BlockState state) {
        return isValid(state, s -> s.is(MIMIC_BLACKLIST));
    }

    // GameTest 用，不依赖还没人加成员的标签
    public static boolean isValid(@Nullable BlockState state, Predicate<BlockState> blacklisted) {
        return state != null
                && !state.isAir()
                && state.getRenderShape() == RenderShape.MODEL
                && !state.hasBlockEntity()
                && !blacklisted.test(state);
    }

    @Nullable
    public static BlockState fromItem(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem blockItem)) {
            return null;
        }
        BlockState state = blockItem.getBlock().defaultBlockState();
        return isValid(state) ? state : null;
    }

    public static boolean isValidItem(ItemStack stack) {
        return fromItem(stack) != null;
    }

    public static ModelData modelData(@Nullable BlockState camo) {
        return camo == null ? ModelData.EMPTY : ModelData.builder().with(CAMO_STATE, camo).build();
    }

    @Nullable
    public static BlockState camoAt(BlockGetter level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        return be == null ? null : be.getModelData().get(CAMO_STATE);
    }

    public static void write(CompoundTag tag, String key, @Nullable BlockState camo) {
        if (camo == null) {
            tag.remove(key);
        } else {
            tag.put(key, NbtUtils.writeBlockState(camo));
        }
    }

    // 用内置方块注册表查：load 时方块实体可能还没有 level。
    // 不做 isValid 校验：数据包改了黑名单不让已经伪装好的方块突然变样，只挡新的伪装
    @Nullable
    @SuppressWarnings("deprecation") // Forge 标了原版注册表过时，但 NbtUtils 要的就是 HolderGetter，原版方块实体读档也这么取（同 StructurePattern）
    public static BlockState read(CompoundTag tag, String key) {
        if (!tag.contains(key, Tag.TAG_COMPOUND)) {
            return null;
        }
        BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag.getCompound(key));
        return state.isAir() ? null : state;
    }

    // 标志 8 = 立刻在主线程重建，免得闪一下旧样子
    public static void clientChanged(BlockEntity be) {
        Level level = be.getLevel();
        if (level == null || !level.isClientSide) {
            return;
        }
        be.requestModelDataUpdate();
        BlockState state = be.getBlockState();
        level.sendBlockUpdated(be.getBlockPos(), state, state, Block.UPDATE_IMMEDIATE);
    }

    // 在模块注册类的 init() 里调（模组构造阶段）；只存 Supplier、不碰客户端类，两端都能调
    public static void registerCamoBlock(Supplier<? extends Block> block) {
        registerCamoBlock(block, null);
    }

    // 同一个方块重复登记时，给了花纹模型的那次覆盖之前的
    public static synchronized void registerCamoBlock(Supplier<? extends Block> block, @Nullable ResourceLocation overlayModel) {
        Objects.requireNonNull(block, "block");
        for (int i = 0; i < CAMO_BLOCKS.size(); i++) {
            if (CAMO_BLOCKS.get(i).block().equals(block)) {
                if (overlayModel != null) {
                    CAMO_BLOCKS.set(i, new Entry(block, overlayModel));
                }
                return;
            }
        }
        CAMO_BLOCKS.add(new Entry(block, overlayModel));
    }

    public static synchronized List<Supplier<? extends Block>> camoBlocks() {
        List<Supplier<? extends Block>> blocks = new ArrayList<>(CAMO_BLOCKS.size());
        for (Entry entry : CAMO_BLOCKS) {
            blocks.add(entry.block());
        }
        return Collections.unmodifiableList(blocks);
    }

    // 要在方块注册完以后调（客户端烘焙模型时）
    @Nullable
    public static synchronized ResourceLocation overlayOf(Block block) {
        for (Entry entry : CAMO_BLOCKS) {
            if (entry.overlay() == null) {
                continue;
            }
            try {
                if (entry.block().get() == block) {
                    return entry.overlay();
                }
            } catch (RuntimeException ignored) {
                // 那个模块没接线（RegistryObject 取不到），当作没登记
            }
        }
        return null;
    }

    // 伪装成半砖、楼梯时，花纹侧面和伪装侧面同平面但顶点不同，深度插值有舍入差，斜看会出一条条细竖线；整格伪装顶点完全一样、不闪，所以不推。
    // 只沿各面法线推、面内不放大，相邻两格的花纹面才刚好对接不重叠；代价是凸角处留一条 1/320 格的缝，1080p 下三格外不到一个像素。
    // 24 位深度、近平面 0.05 时这个距离在约 30 格内仍是深度舍入误差的三倍以上；原作外扩 0.01 像素，这里取大些给远处留余量。
    public static final float OVERLAY_PUSH = 0.05F / 16F;

    /**
     * 伪装时叠的花纹要不要往外推 {@link #OVERLAY_PUSH}：被模仿方块的碰撞箱不是整格就推。
     * 用碰撞箱是因为方块状态缓存里有现成的结果，区块渲染线程上每个面问一次也不花时间；
     * 碰撞箱比外观小的（灵魂沙、蜂蜜块这类）也会推，无害。别的模组的方块在空世界里算形状抛异常时按要推处理。两端都能调。
     */
    public static boolean overlayPushedOut(BlockState camo) {
        try {
            return !camo.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        } catch (RuntimeException e) {
            return true;
        }
    }

    public static synchronized Set<ResourceLocation> overlayModels() {
        Set<ResourceLocation> models = new LinkedHashSet<>();
        for (Entry entry : CAMO_BLOCKS) {
            if (entry.overlay() != null) {
                models.add(entry.overlay());
            }
        }
        return Collections.unmodifiableSet(models);
    }
}
