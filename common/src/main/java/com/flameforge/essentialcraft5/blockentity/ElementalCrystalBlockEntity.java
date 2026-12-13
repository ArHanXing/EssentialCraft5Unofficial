package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.api.IElementalCrystal;
import com.flameforge.essentialcraft5.block.ElementalCrystalBlock;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.data.CrystalData;
import com.flameforge.essentialcraft5.data.ECDataComponents;
import com.flameforge.essentialcraft5.registry.ECCrystal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 长满以后既不长也不突变：原作突变写在生长的分支里。数据照原作用 double 存，NBT 键也和原作一样。
// 同步只在大小跨过整数（渲染按整数缩放）或元素变了时发，原作每 60 tick 把整份 NBT 发给 32 格内所有人
public class ElementalCrystalBlockEntity extends BlockEntity implements IElementalCrystal {

    public static final class Config {
        public static ModConfigSpec.DoubleValue mutationChance;
        public static ModConfigSpec.DoubleValue growthModifier;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("elemental_crystal");
            mutationChance = builder.comment("Chance per tick for a growing crystal to mutate: a random element changes by -2..+2 (clamped to 0..100).",
                            "生长中的水晶每 tick 突变的几率：随机一个元素变化 −2～+2（夹在 0～100）")
                    .defineInRange("mutation_chance", 0.001D, 0D, 1D);
            growthModifier = builder.comment("Size gained per tick = 0.002 × this (size 1 → 100 takes 49,500 ticks at 1.0).",
                            "每 tick 长大 0.002 × 这个值（1.0 时从 1 长到 100 要 49 500 tick）")
                    .defineInRange("growth_modifier", 1D, 0D, 1000D);
            builder.pop();
        }
    }

    /** 原作每 tick 的基础生长量 */
    public static final double BASE_GROWTH = 0.002D;
    public static final String TAG_SIZE = "size";
    /** 方块实体 NBT 里的全部数据键（掉落时原样复制进物品的 BlockEntityTag） */
    public static final List<String> DATA_KEYS = List.of(TAG_SIZE,
            Element.FIRE.getSerializedName(), Element.WATER.getSerializedName(),
            Element.EARTH.getSerializedName(), Element.AIR.getSerializedName());

    private double size;
    private final double[] elements = new double[4];
    private boolean lightChecked;

    public ElementalCrystalBlockEntity(BlockPos pos, BlockState state) {
        super(ECCrystal.ELEMENTAL_CRYSTAL_BE.get(), pos, state);
    }

    @Override
    public float size() {
        return (float) size;
    }

    @Override
    public float element(Element element) {
        return (float) elements[element.ordinal()];
    }

    public double exactSize() {
        return size;
    }

    public double exactElement(Element element) {
        return elements[element.ordinal()];
    }

    // 在 double 上夹：把 float 的变化量加回 double 字段会差一点到不了 100。只在服务端调
    @Override
    public float mutate(Element element, float delta) {
        if (element == null || !Float.isFinite(delta)) {
            return 0F;
        }
        double change = applyMutation(element, delta);
        if (change != 0D) {
            sync();
        }
        return (float) change;
    }

    private double applyMutation(Element element, double delta) {
        int i = element.ordinal();
        double old = elements[i];
        double next = Mth.clamp(old + delta, MIN_ELEMENT, MAX_ELEMENT);
        if (next == old) {
            return 0D;
        }
        elements[i] = next;
        markSaved();
        return next - old;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ElementalCrystalBlockEntity be) {
        be.tickServer(level, pos, state);
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, ElementalCrystalBlockEntity be) {
        if (be.size < MAX_SIZE) {
            RandomSource random = level.random;
            level.addParticle(ParticleTypes.ENCHANT, pos.getX() + random.nextFloat(), pos.getY() + 1D, pos.getZ() + random.nextFloat(), 0D, 0D, 0D);
        }
    }

    private void tickServer(Level level, BlockPos pos, BlockState state) {
        if (!lightChecked) {
            lightChecked = true;
            updateLight(level, pos, state);
        }
        if (size >= MAX_SIZE) {
            return;
        }
        boolean resync = false;
        double growth = BASE_GROWTH * ECConfig.get(Config.growthModifier);
        if (growth > 0D) {
            int before = (int) size;
            size = Math.min(MAX_SIZE, size + growth);
            markSaved();
            if ((int) size != before) {
                resync = true;
                updateLight(level, pos, state);
            }
        }
        RandomSource random = level.random;
        if (random.nextDouble() < ECConfig.get(Config.mutationChance)) {
            Element element = Element.byIndex(random.nextInt(4));
            int delta = random.nextInt(3) - random.nextInt(3);
            if (element != null && applyMutation(element, delta) != 0D) {
                resync = true;
            }
        }
        if (resync) {
            sync();
        }
    }

    // 同原作 getLightValue
    public static int lightFor(double size) {
        if (!(size > 0D)) {
            return 0;
        }
        return Mth.clamp((int) (size / MAX_SIZE * 15D), 0, 15);
    }

    // 亮度放在方块状态里：光照引擎只在状态变化时重算
    private void updateLight(Level level, BlockPos pos, BlockState state) {
        int light = lightFor(size);
        if (state.hasProperty(ElementalCrystalBlock.LIGHT) && state.getValue(ElementalCrystalBlock.LIGHT) != light) {
            level.setBlock(pos, state.setValue(ElementalCrystalBlock.LIGHT, light), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    /** 只标记区块需要保存（不像 setChanged 那样通知比较器） */
    private void markSaved() {
        if (level != null && !level.isClientSide) {
            level.blockEntityChanged(worldPosition);
        }
    }

    private void sync() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private void writeData(CompoundTag tag) {
        tag.putDouble(TAG_SIZE, size);
        for (Element element : Element.values()) {
            tag.putDouble(element.getSerializedName(), elements[element.ordinal()]);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeData(tag);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        size = sanitize(tag.getDouble(TAG_SIZE), MAX_SIZE);
        for (Element element : Element.values()) {
            elements[element.ordinal()] = sanitize(tag.getDouble(element.getSerializedName()), MAX_ELEMENT);
        }
        lightChecked = false;
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        CrystalData data = input.get(ECDataComponents.CRYSTAL.get());
        if (data == null) {
            return;
        }
        size = sanitize(data.size(), MAX_SIZE);
        elements[Element.FIRE.ordinal()] = sanitize(data.fire(), MAX_ELEMENT);
        elements[Element.WATER.ordinal()] = sanitize(data.water(), MAX_ELEMENT);
        elements[Element.EARTH.ordinal()] = sanitize(data.earth(), MAX_ELEMENT);
        elements[Element.AIR.ordinal()] = sanitize(data.air(), MAX_ELEMENT);
        lightChecked = false;
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        components.set(ECDataComponents.CRYSTAL.get(), crystalData());
    }

    public CrystalData crystalData() {
        return new CrystalData(size, elements[Element.FIRE.ordinal()], elements[Element.WATER.ordinal()],
                elements[Element.EARTH.ordinal()], elements[Element.AIR.ordinal()]);
    }

    /** 这几个键已经在水晶组件里，别再留一份在 block_entity_data */
    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        for (String key : DATA_KEYS) {
            tag.remove(key);
        }
    }

    // 手改的 NBT、旧数据可能越界或是 NaN
    private static double sanitize(double value, double max) {
        return value > 0D ? Math.min(value, max) : 0D;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** 水晶模型会伸进支撑方块、也会伸出本格，渲染包围盒往外扩一格 */
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(1D);
    }
}
