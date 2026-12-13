package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IElementalCrystal;
import com.flameforge.essentialcraft5.api.IElementalCrystal.Element;
import com.flameforge.essentialcraft5.blockentity.ElementalCrystalBlockEntity;
import com.flameforge.essentialcraft5.registry.ECCrystal;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// 数据放在 BlockEntityTag，放下时原版自动读进方块实体；原作直接放在物品 NBT 顶层（float），不沿用。
// 原作拼颜色时绿、蓝两个通道写反了，水之水晶显示成绿色，这里按 RGB 拼。
public class ElementalCrystalItem extends BlockItem implements CreativeVariants {

    // 原版物品属性要夹在 0~1，所以属性值是 档位 / 20；模型阈值 stageThreshold 和它用同一个 float 算式
    public static final ResourceLocation SIZE_PREDICATE = EssentialCraft5.id("size");
    public static final int STAGES = 20;

    /** 原作注释里的五种颜色：中性 D5F3F4、火 7D210B（实际用的是 130,33,11）、水 3298D4、地 114F1C、风 858D92 */
    private static final int[] NEUTRAL = {213, 243, 244};
    private static final int[][] ELEMENT_COLORS = {{130, 33, 11}, {50, 152, 212}, {17, 79, 28}, {133, 141, 146}};
    private static final double NEUTRAL_WEIGHT = 10D;
    private static final ChatFormatting[] ELEMENT_FORMATS = {ChatFormatting.RED, ChatFormatting.AQUA, ChatFormatting.DARK_GREEN, ChatFormatting.GRAY};

    public ElementalCrystalItem(Block block, Properties properties) {
        super(block, properties);
    }

    public static double size(ItemStack stack) {
        CompoundTag tag = BlockItem.getBlockEntityData(stack);
        return tag == null ? 0D : clamp(tag.getDouble(ElementalCrystalBlockEntity.TAG_SIZE));
    }

    public static double element(ItemStack stack, Element element) {
        CompoundTag tag = BlockItem.getBlockEntityData(stack);
        return tag == null ? 0D : clamp(tag.getDouble(element.getSerializedName()));
    }

    private static double clamp(double value) {
        return value > 0D ? Math.min(value, IElementalCrystal.MAX_SIZE) : 0D;
    }

    public static ItemStack create(double size, double fire, double water, double earth, double air) {
        ItemStack stack = new ItemStack(ECCrystal.ELEMENTAL_CRYSTAL.get());
        CompoundTag tag = new CompoundTag();
        tag.putDouble(ElementalCrystalBlockEntity.TAG_SIZE, size);
        tag.putDouble(Element.FIRE.getSerializedName(), fire);
        tag.putDouble(Element.WATER.getSerializedName(), water);
        tag.putDouble(Element.EARTH.getSerializedName(), earth);
        tag.putDouble(Element.AIR.getSerializedName(), air);
        writeData(stack, tag);
        return stack;
    }

    // 不写方块实体类型 id：战利品表 copy_nbt 掉下来的水晶也没有 id，两边一致才能堆叠；放置时原版不看 id
    public static void writeData(ItemStack stack, CompoundTag data) {
        stack.addTagElement(BlockItem.BLOCK_ENTITY_TAG, data);
    }

    public static int stage(ItemStack stack) {
        return Mth.clamp(Mth.floor(size(stack)) / 5, 0, STAGES);
    }

    public static float sizeProperty(ItemStack stack) {
        return stageThreshold(stage(stack));
    }

    // 和 sizeProperty 同一个算式，float 要完全相等
    public static float stageThreshold(int stage) {
        return stage / (float) STAGES;
    }

    // 按原作 getColorFromItemstack，中性权重 10；原作最后拼成 (r<<16)+(b<<8)+g，绿蓝写反了
    public static int color(ItemStack stack) {
        double[] weights = new double[4];
        double total = NEUTRAL_WEIGHT;
        for (Element element : Element.values()) {
            weights[element.ordinal()] = element(stack, element);
            total += weights[element.ordinal()];
        }
        int rgb = 0;
        for (int channel = 0; channel < 3; channel++) {
            double value = NEUTRAL[channel] * NEUTRAL_WEIGHT;
            for (int i = 0; i < 4; i++) {
                value += ELEMENT_COLORS[i][channel] * weights[i];
            }
            rgb = (rgb << 8) | Mth.clamp((int) (value / total), 0, 255);
        }
        return rgb;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        double size = size(stack);
        tooltip.add(Component.translatable("tooltip.essentialcraft5.elemental_crystal.size", (int) size).withStyle(ChatFormatting.GRAY));
        for (Element element : Element.values()) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.elemental_crystal." + element.getSerializedName(),
                    (int) element(stack, element)).withStyle(ELEMENT_FORMATS[element.ordinal()]));
        }
        if (size >= IElementalCrystal.MAX_SIZE) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.elemental_crystal.grown").withStyle(ChatFormatting.GOLD));
        }
    }

    // 原作 getSubBlocks：不带数据的一个，再按大小 0 / 25 / 50 / 75 / 100 各放 6 个；
    // 创造模式的「方块」页目前不展开方块物品的变体
    @Override
    public List<ItemStack> creativeVariants() {
        List<ItemStack> list = new ArrayList<>();
        list.add(new ItemStack(this));
        for (int i = 0; i < 5; i++) {
            double size = i * 25D;
            for (int j = 0; j < 4; j++) {
                double[] e = new double[4];
                e[j] = IElementalCrystal.MAX_ELEMENT;
                list.add(create(size, e[0], e[1], e[2], e[3]));
            }
            list.add(create(size, 100D, 100D, 100D, 100D));
            list.add(create(size, 0D, 0D, 0D, 0D));
        }
        return list;
    }
}
