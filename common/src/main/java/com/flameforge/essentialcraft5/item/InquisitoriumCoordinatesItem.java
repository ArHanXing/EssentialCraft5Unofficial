package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.blockentity.PlayerPentacleBlockEntity;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECInquisitorium;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 召唤审判庭信标成功时也给召唤者补发 arrived：先做好信标再来的人没拿着坐标走过来。
// 方向、距离客户端按 NBT 自己算，不发包；做信标时整份 NBT 带进信标。
public class InquisitoriumCoordinatesItem extends Item {

    public static final String TAG_DIM = "Dim";
    public static final String TAG_X = "X";
    public static final String TAG_Z = "Z";
    // 信标方块实体、掉落表 copy_nbt 共用这三个键
    public static final List<String> KEYS = List.of(TAG_DIM, TAG_X, TAG_Z);
    public static final int ARRIVAL_INTERVAL = 20;

    public record Target(ResourceLocation dimension, int x, int z) {

        public double horizontalDistance(double fromX, double fromZ) {
            double dx = x + 0.5D - fromX;
            double dz = z + 0.5D - fromZ;
            return Math.sqrt(dx * dx + dz * dz);
        }

        public boolean isIn(Level level) {
            return level.dimension().location().equals(dimension) || (dimension.equals(ECHoanna.ID) && ECHoanna.isHoanna(level));
        }

        public void write(CompoundTag tag) {
            tag.putString(TAG_DIM, dimension.toString());
            tag.putInt(TAG_X, x);
            tag.putInt(TAG_Z, z);
        }

        @Nullable
        public static Target read(@Nullable CompoundTag tag) {
            if (tag == null || !tag.contains(TAG_DIM, Tag.TAG_STRING) || !tag.contains(TAG_X, Tag.TAG_ANY_NUMERIC)
                    || !tag.contains(TAG_Z, Tag.TAG_ANY_NUMERIC)) {
                return null;
            }
            ResourceLocation dimension = ResourceLocation.tryParse(tag.getString(TAG_DIM));
            return dimension == null ? null : new Target(dimension, tag.getInt(TAG_X), tag.getInt(TAG_Z));
        }
    }

    public InquisitoriumCoordinatesItem(Properties properties) {
        super(properties);
    }

    public static ItemStack create(Target target) {
        ItemStack stack = new ItemStack(ECInquisitorium.INQUISITORIUM_COORDINATES.get());
        StackData.edit(stack, target::write);
        return stack;
    }

    @Nullable
    public static Target target(ItemStack stack) {
        return Target.read(StackData.peekOrNull(stack));
    }

    public static boolean checkArrival(ServerPlayer player, ItemStack stack) {
        Target target = target(stack);
        if (target == null || !target.isIn(player.level())) {
            return false;
        }
        if (target.horizontalDistance(player.getX(), player.getZ()) > ECInquisitorium.Rules.values().arriveRadius()) {
            return false;
        }
        PlayerPentacleBlockEntity.award(player, ECInquisitorium.ADVANCEMENT_ARRIVED, ECInquisitorium.ADVANCEMENT_CRITERION);
        return true;
    }

    // dx / dz 是目标减自己（北是 −Z、东是 +X）；两端共用
    public static int heading(double dx, double dz) {
        double degrees = Math.toDegrees(Math.atan2(dx, -dz));
        if (degrees < 0D) {
            degrees += 360D;
        }
        return (int) Math.round(degrees / 45D) % 8;
    }

    public static String headingKey(int heading) {
        return "direction.essentialcraft5." + Math.floorMod(heading, 8);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide || !(entity instanceof ServerPlayer player)) {
            return;
        }
        if (!selected && player.getOffhandItem() != stack) {
            return;
        }
        if ((player.tickCount + player.getId()) % ARRIVAL_INTERVAL == 0) {
            checkArrival(player, stack);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Target target = target(stack);
        if (target == null) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.inquisitorium_coordinates.blank").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        tooltip.add(where(target).withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("tooltip.essentialcraft5.inquisitorium_coordinates.usage").withStyle(ChatFormatting.GRAY));
    }

    public static MutableComponent where(Target target) {
        return target.dimension().equals(ECHoanna.ID)
                ? Component.translatable("tooltip.essentialcraft5.inquisitorium_coordinates.hoanna", target.x(), target.z())
                : Component.translatable("tooltip.essentialcraft5.inquisitorium_coordinates.other", target.dimension().toString(), target.x(), target.z());
    }
}
