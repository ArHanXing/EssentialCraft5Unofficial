package com.flameforge.essentialcraft5.util;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.util.UUID;

// 掉落物指定了拾取人、又不是机器主人的，机器一律不碰。
// thrower、target、pickupDelay 都是 private 没有 getter，按 SRG 名反射（混合端那边是 public，名字没变）；找不到时退回读 NBT。
public final class ECItemEntities {

    // 同原版 ItemEntity 的私有常量 INFINITE_PICKUP_DELAY（setNeverPickUp 用的）
    public static final int NEVER_PICK_UP_DELAY = 32767;
    private static final String FORGE_RELEASE_KEY = "essentialcraft5_forge_release_until";

    @Nullable
    private static final Field THROWER = field("f_31988_", UUID.class);
    @Nullable
    private static final Field TARGET = field("f_265881_", UUID.class);
    @Nullable
    private static final Field PICKUP_DELAY = field("f_31986_", int.class);

    private ECItemEntities() {
    }

    @Nullable
    public static UUID target(ItemEntity item) {
        return uuid(item, TARGET, "Owner");
    }

    @Nullable
    public static UUID thrower(ItemEntity item) {
        return uuid(item, THROWER, "Thrower");
    }

    // 玩家已经死了或下线时直接在原地生成掉落物：死亡掉落已经撒过，再塞进背包重生时就没了；下线的存档已经写过。
    // 代破坏、代放置的事件监听器可能中途把玩家弄死，退回材料、交付掉落都走这里。
    public static void giveOrDrop(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        if (!player.isAlive() || player.isRemoved() || player.hasDisconnected()) {
            ItemEntity entity = new ItemEntity(player.level(), player.getX(), player.getY() + 0.5D, player.getZ(), stack);
            entity.setDefaultPickUpDelay();
            player.level().addFreshEntity(entity);
            return;
        }
        ItemHandlerHelper.giveItemToPlayer(player, stack);
    }

    public static int pickupDelay(ItemEntity item) {
        if (PICKUP_DELAY != null) {
            try {
                return PICKUP_DELAY.getInt(item);
            } catch (IllegalAccessException | IllegalArgumentException e) {
            }
        }
        return nbt(item).getShort("PickupDelay");
    }

    // 和 pickableBy 是两回事，机器两个都要查
    public static boolean neverPickUp(ItemEntity item) {
        return pickupDelay(item) == NEVER_PICK_UP_DELAY;
    }

    // 机器用主人的 UUID 问，没有主人传 null。不看丢出者，也不看拾取延迟（另查 neverPickUp）
    public static boolean pickableBy(ItemEntity item, @Nullable UUID player) {
        UUID target = target(item);
        return target == null || target.equals(player);
    }

    // 相邻两台锻炉共用边上的格子时，只有被右键的那台记着刚放开过，另一台下一轮又会托住，玩家捡不回来。
    // 方块被拆时的放开不打标记，共用格子的另一台接着托是对的。
    public static void markForgeReleased(ItemEntity item, long until) {
        item.getPersistentData().putLong(FORGE_RELEASE_KEY, until);
    }

    // getPersistentData() 对没有数据的实体会建一个空的 ForgeData，调用方先用别的条件筛过再问
    public static boolean forgeReleased(ItemEntity item, long now) {
        CompoundTag data = item.getPersistentData();
        if (!data.contains(FORGE_RELEASE_KEY, Tag.TAG_LONG)) {
            return false;
        }
        if (data.getLong(FORGE_RELEASE_KEY) > now) {
            return true;
        }
        data.remove(FORGE_RELEASE_KEY);
        return false;
    }

    @Nullable
    private static UUID uuid(ItemEntity item, @Nullable Field field, String nbtKey) {
        if (field != null) {
            try {
                return (UUID) field.get(item);
            } catch (IllegalAccessException | IllegalArgumentException | ClassCastException e) {
            }
        }
        CompoundTag tag = nbt(item);
        return tag.hasUUID(nbtKey) ? tag.getUUID(nbtKey) : null;
    }

    private static CompoundTag nbt(ItemEntity item) {
        CompoundTag tag = new CompoundTag();
        item.addAdditionalSaveData(tag);
        return tag;
    }

    @Nullable
    private static Field field(String srgName, Class<?> type) {
        try {
            Field field = ObfuscationReflectionHelper.findField(ItemEntity.class, srgName);
            if (field.getType() == type) {
                return field;
            }
            EssentialCraft5.LOGGER.warn("ItemEntity 的字段 {} 类型是 {}，不是 {}，改为读 NBT", srgName, field.getType(), type);
            return null;
        } catch (RuntimeException e) {
            EssentialCraft5.LOGGER.warn("找不到 ItemEntity 的字段 {}，改为读 NBT 判断掉落物的归属", srgName, e);
            return null;
        }
    }
}
