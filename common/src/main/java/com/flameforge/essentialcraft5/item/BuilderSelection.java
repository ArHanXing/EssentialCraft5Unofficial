package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.data.StackData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// NBT 和 mru 键并列，工作台换模式时整份带过去；没有 shape、size 两个键就是两点，和老魔杖行为一样。
// 点记维度（原作不存，到下界会照同样的坐标改）；选定方块只存方块不存状态，放的时候按物品自己的放置规则算。
public final class BuilderSelection {

    public static final String TAG_FIRST = "point1";
    public static final String TAG_SECOND = "point2";
    public static final String TAG_DIMENSION = "dimension";
    public static final String TAG_BLOCK = "stored_block";
    public static final String TAG_SHAPE = "builder_shape";
    public static final String TAG_SIZE = "builder_size";

    private BuilderSelection() {
    }

    @Nullable
    public static BlockPos first(ItemStack stack) {
        return point(stack, TAG_FIRST);
    }

    @Nullable
    public static BlockPos second(ItemStack stack) {
        return point(stack, TAG_SECOND);
    }

    @Nullable
    private static BlockPos point(ItemStack stack, String key) {
        CompoundTag tag = StackData.peekOrNull(stack);
        if (tag == null || !tag.contains(key, Tag.TAG_INT_ARRAY)) {
            return null;
        }
        int[] xyz = tag.getIntArray(key);
        return xyz.length == 3 ? new BlockPos(xyz[0], xyz[1], xyz[2]) : null;
    }

    @Nullable
    public static ResourceLocation dimension(ItemStack stack) {
        CompoundTag tag = StackData.peekOrNull(stack);
        return tag == null || !tag.contains(TAG_DIMENSION, Tag.TAG_STRING) ? null : ResourceLocation.tryParse(tag.getString(TAG_DIMENSION));
    }

    public static boolean hasBothPoints(ItemStack stack) {
        return first(stack) != null && second(stack) != null && dimension(stack) != null;
    }

    public static boolean inDimension(ItemStack stack, ResourceKey<Level> dimension) {
        return dimension.location().equals(dimension(stack));
    }

    public static void setFirst(ItemStack stack, BlockPos pos, ResourceKey<Level> dimension) {
        StackData.edit(stack, tag -> {
            tag.putIntArray(TAG_FIRST, new int[] {pos.getX(), pos.getY(), pos.getZ()});
            tag.remove(TAG_SECOND);
            tag.putString(TAG_DIMENSION, dimension.location().toString());
        });
    }

    public static void setSecond(ItemStack stack, BlockPos pos) {
        StackData.edit(stack, d -> d.putIntArray(TAG_SECOND, new int[] {pos.getX(), pos.getY(), pos.getZ()}));
    }

    public static boolean clearPoints(ItemStack stack) {
        CompoundTag tag = StackData.peekOrNull(stack);
        if (tag == null || !tag.contains(TAG_FIRST) && !tag.contains(TAG_SECOND)) {
            return false;
        }
        StackData.remove(stack, TAG_FIRST, TAG_SECOND, TAG_DIMENSION);
        return true;
    }

    @Nullable
    public static ResourceLocation storedBlock(ItemStack stack) {
        CompoundTag tag = StackData.peekOrNull(stack);
        return tag == null || !tag.contains(TAG_BLOCK, Tag.TAG_STRING) ? null : ResourceLocation.tryParse(tag.getString(TAG_BLOCK));
    }

    public static void setStoredBlock(ItemStack stack, ResourceLocation block) {
        StackData.edit(stack, d -> d.putString(TAG_BLOCK, block.toString()));
    }

    public static BuilderShape shape(ItemStack stack) {
        BuilderTier tier = BuilderTier.of(stack);
        CompoundTag tag = StackData.peekOrNull(stack);
        if (tag == null || !tag.contains(TAG_SHAPE, Tag.TAG_STRING)) {
            return tier.defaultShape();
        }
        BuilderShape shape = BuilderShape.byId(tag.getString(TAG_SHAPE));
        return shape == null || !tier.allows(shape) ? tier.defaultShape() : shape;
    }

    public static void setShape(ItemStack stack, BuilderShape shape) {
        StackData.edit(stack, d -> d.putString(TAG_SHAPE, shape.id()));
    }

    // 尺寸按形状分开存（{plane: [w, l, h], line: […], wall: […]}），换形状不会互相冲掉；竖墙存成 [w, 1, h]
    public static int[] size(ItemStack stack, BuilderShape shape) {
        CompoundTag tag = StackData.peekOrNull(stack);
        boolean wall = shape == BuilderShape.WALL;
        if (tag != null && tag.contains(TAG_SIZE, Tag.TAG_COMPOUND)) {
            CompoundTag sizes = tag.getCompound(TAG_SIZE);
            if (sizes.contains(shape.id(), Tag.TAG_INT_ARRAY)) {
                int[] whl = sizes.getIntArray(shape.id());
                if (wall ? whl.length >= 3 : whl.length >= 2) {
                    return new int[] {whl[0], wall ? whl[2] : whl[1]};
                }
            }
        }
        return new int[] {shape.defaultWidth(), shape.defaultLength()};
    }

    public static void setSize(ItemStack stack, BuilderShape shape, int width, int second) {
        StackData.edit(stack, tag -> {
            CompoundTag sizes = tag.contains(TAG_SIZE, Tag.TAG_COMPOUND) ? tag.getCompound(TAG_SIZE) : new CompoundTag();
            sizes.putIntArray(shape.id(), shape == BuilderShape.WALL ? new int[] {width, 1, second} : new int[] {width, second, 1});
            tag.put(TAG_SIZE, sizes);
        });
    }

    public static BoundingBox box(BlockPos a, BlockPos b) {
        return BoundingBox.fromCorners(a, b);
    }

    // 用 long：坐标差很大时 int 会溢出
    public static long volume(BlockPos a, BlockPos b) {
        return (long) (Math.abs(a.getX() - b.getX()) + 1) * (Math.abs(a.getY() - b.getY()) + 1) * (Math.abs(a.getZ() - b.getZ()) + 1);
    }

    // 同原作 DummyDistance，一格到隔壁一格是 1
    public static double distance(BlockPos a, BlockPos b) {
        return Math.sqrt(a.distSqr(b));
    }

    public static int cellCount(BoundingBox box) {
        return box.getXSpan() * box.getYSpan() * box.getZSpan();
    }

    public static BlockPos cellAt(BoundingBox box, int index, boolean bottomUp) {
        int sizeX = box.getXSpan();
        int sizeZ = box.getZSpan();
        int perLayer = sizeX * sizeZ;
        int layer = index / perLayer;
        int rest = index % perLayer;
        int y = bottomUp ? box.minY() + layer : box.maxY() - layer;
        return new BlockPos(box.minX() + rest / sizeZ, y, box.minZ() + rest % sizeZ);
    }

    public static double distanceSqToBox(Vec3 point, BoundingBox box) {
        double dx = Math.max(Math.max(box.minX() - point.x, 0D), point.x - (box.maxX() + 1D));
        double dy = Math.max(Math.max(box.minY() - point.y, 0D), point.y - (box.maxY() + 1D));
        double dz = Math.max(Math.max(box.minZ() - point.z, 0D), point.z - (box.maxZ() + 1D));
        return dx * dx + dy * dy + dz * dz;
    }

    public static AABB outline(BlockPos first, @Nullable BlockPos second) {
        BlockPos other = second == null ? first : second;
        return new AABB(Math.min(first.getX(), other.getX()), Math.min(first.getY(), other.getY()), Math.min(first.getZ(), other.getZ()),
                Math.max(first.getX(), other.getX()) + 1, Math.max(first.getY(), other.getY()) + 1, Math.max(first.getZ(), other.getZ()) + 1);
    }
}
