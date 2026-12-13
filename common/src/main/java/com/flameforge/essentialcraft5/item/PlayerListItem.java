package com.flameforge.essentialcraft5.item;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

// 判定只比 UUID，名字只用来显示：原作按 UUID 查名字只认得在线的人；离线模式改名就是另一个人。
// 安全靠线圈那边：界面只给主人和名单上的人开、名单格只有主人和创造模式能拿放、不收漏斗，别人加不进自己的名字。
public class PlayerListItem extends Item {

    public static final int MAX_ENTRIES = 64;
    /** 读 NBT 时最多读几条（手工改过的物品可能远超上限） */
    public static final int MAX_READ = 256;
    /** 名字最多保留几个字符（原版玩家名 16 个字符以内） */
    public static final int MAX_NAME_LENGTH = 32;
    public static final int TOOLTIP_NAMES = 10;

    public static final String TAG_PLAYERS = "players";
    public static final String TAG_UUID = "uuid";
    public static final String TAG_NAME = "name";

    public enum AddResult {
        ADDED, ALREADY_LISTED, FULL
    }

    public PlayerListItem(Properties properties) {
        super(properties);
    }

    public static Set<UUID> uuids(ItemStack stack) {
        ListTag list = players(stack);
        if (list == null) {
            return Set.of();
        }
        Set<UUID> result = new LinkedHashSet<>();
        for (int i = 0; i < list.size() && i < MAX_READ; i++) {
            UUID id = readUuid(list.getCompound(i));
            if (id != null) {
                result.add(id);
            }
        }
        return Collections.unmodifiableSet(result);
    }

    public static List<String> names(ItemStack stack) {
        ListTag list = players(stack);
        if (list == null) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (int i = 0; i < list.size() && i < MAX_READ; i++) {
            CompoundTag entry = list.getCompound(i);
            if (readUuid(entry) != null) {
                String name = entry.getString(TAG_NAME);
                result.add(name.length() > MAX_NAME_LENGTH ? name.substring(0, MAX_NAME_LENGTH) : name);
            }
        }
        return result;
    }

    public static boolean contains(ItemStack stack, UUID id) {
        return uuids(stack).contains(id);
    }

    public static int size(ItemStack stack) {
        return uuids(stack).size();
    }

    public static AddResult add(ItemStack stack, UUID id, String name) {
        if (!(stack.getItem() instanceof PlayerListItem)) {
            return AddResult.FULL;
        }
        Set<UUID> current = uuids(stack);
        if (current.contains(id)) {
            return AddResult.ALREADY_LISTED;
        }
        if (current.size() >= MAX_ENTRIES) {
            return AddResult.FULL;
        }
        // 在副本上改、整份换上去：线圈按物品实例 + NBT 实例缓存名单，换一个新的 CompoundTag 保证缓存一定失效
        CompoundTag tag = stack.getTag() == null ? new CompoundTag() : stack.getTag().copy();
        ListTag list = tag.getList(TAG_PLAYERS, Tag.TAG_COMPOUND);
        CompoundTag entry = new CompoundTag();
        entry.put(TAG_UUID, NbtUtils.createUUID(id));
        entry.putString(TAG_NAME, name.length() > MAX_NAME_LENGTH ? name.substring(0, MAX_NAME_LENGTH) : name);
        list.add(entry);
        tag.put(TAG_PLAYERS, list);
        stack.setTag(tag);
        return AddResult.ADDED;
    }

    // 删到空时去掉整个 NBT，和新做的一样，才能堆叠
    public static boolean remove(ItemStack stack, UUID id) {
        ListTag list = players(stack);
        if (list == null) {
            return false;
        }
        ListTag kept = new ListTag();
        boolean removed = false;
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            if (id.equals(readUuid(entry))) {
                removed = true;
            } else {
                kept.add(entry.copy());
            }
        }
        if (!removed) {
            return false;
        }
        CompoundTag tag = stack.getOrCreateTag().copy();
        if (kept.isEmpty()) {
            tag.remove(TAG_PLAYERS);
        } else {
            tag.put(TAG_PLAYERS, kept);
        }
        stack.setTag(tag.isEmpty() ? null : tag);
        return true;
    }

    @Nullable
    private static ListTag players(ItemStack stack) {
        if (!(stack.getItem() instanceof PlayerListItem)) {
            return null;
        }
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(TAG_PLAYERS, Tag.TAG_LIST) ? tag.getList(TAG_PLAYERS, Tag.TAG_COMPOUND) : null;
    }

    @Nullable
    private static UUID readUuid(CompoundTag entry) {
        Tag raw = entry.get(TAG_UUID);
        if (raw == null || raw.getId() != Tag.TAG_INT_ARRAY || entry.getIntArray(TAG_UUID).length != 4) {
            return null;
        }
        return NbtUtils.loadUUID(raw);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            Component message;
            if (player.isShiftKeyDown()) {
                message = remove(stack, player.getUUID())
                        ? Component.translatable("message.essentialcraft5.player_list.removed_self").withStyle(ChatFormatting.YELLOW)
                        : Component.translatable("message.essentialcraft5.player_list.not_listed").withStyle(ChatFormatting.GRAY);
            } else {
                message = switch (add(stack, player.getUUID(), player.getGameProfile().getName())) {
                    case ADDED -> Component.translatable("message.essentialcraft5.player_list.added_self").withStyle(ChatFormatting.GREEN);
                    case ALREADY_LISTED -> Component.translatable("message.essentialcraft5.player_list.already_self").withStyle(ChatFormatting.GRAY);
                    case FULL -> Component.translatable("message.essentialcraft5.player_list.full", MAX_ENTRIES).withStyle(ChatFormatting.RED);
                };
            }
            player.displayClientMessage(message, true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    // 改手上那一件：原版对实体右键时，创造模式传进来的是一份副本（Player.interactOn），改副本等于没改
    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!(target instanceof Player other)) {
            return InteractionResult.PASS;
        }
        if (player.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        ItemStack held = player.getItemInHand(hand);
        if (!(held.getItem() instanceof PlayerListItem)) {
            return InteractionResult.PASS;
        }
        String name = other.getGameProfile().getName();
        Component message = switch (add(held, other.getUUID(), name)) {
            case ADDED -> Component.translatable("message.essentialcraft5.player_list.added_other", name).withStyle(ChatFormatting.GREEN);
            case ALREADY_LISTED -> Component.translatable("message.essentialcraft5.player_list.already_other", name).withStyle(ChatFormatting.GRAY);
            case FULL -> Component.translatable("message.essentialcraft5.player_list.full", MAX_ENTRIES).withStyle(ChatFormatting.RED);
        };
        player.displayClientMessage(message, true);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        List<String> names = names(stack);
        if (names.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.player_list.empty").withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.player_list.count", names.size()).withStyle(ChatFormatting.GRAY));
            for (int i = 0; i < names.size() && i < TOOLTIP_NAMES; i++) {
                tooltip.add(Component.translatable("tooltip.essentialcraft5.player_list.entry", names.get(i)).withStyle(ChatFormatting.DARK_AQUA));
            }
            if (names.size() > TOOLTIP_NAMES) {
                tooltip.add(Component.translatable("tooltip.essentialcraft5.player_list.more", names.size() - TOOLTIP_NAMES)
                        .withStyle(ChatFormatting.DARK_AQUA));
            }
        }
        for (int i = 0; i < 4; i++) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.player_list.usage." + i).withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
