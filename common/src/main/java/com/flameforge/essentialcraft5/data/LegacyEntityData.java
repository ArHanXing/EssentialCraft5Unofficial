package com.flameforge.essentialcraft5.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * 实体读档前把 Forge 1.20.1 的位置改写成 NeoForge 读的位置：ForgeData → NeoForgeData；
 * ForgeCaps 下的玩家数据、Curios 饰品栏 → neoforge:attachments。只在见到旧键时动手，新存档原样不动。
 */
public final class LegacyEntityData {

    private static final String FORGE_DATA = "ForgeData";
    private static final String NEO_DATA = "NeoForgeData";
    private static final String FORGE_CAPS = "ForgeCaps";
    private static final String ATTACHMENTS = "neoforge:attachments";
    /** 和 PlayerDataEvents.PLAYER_DATA 的登记名一致 */
    public static final String PLAYER_DATA = "essentialcraft5:player_data";
    public static final String CURIOS = "curios:inventory";

    /** 升级器把认不出的 UUID 修饰 id 写成 minecraft:<uuid> */
    private static final String UPGRADED_UUID_PREFIX = "minecraft:";

    private LegacyEntityData() {
    }

    public static void migrate(CompoundTag tag) {
        if (tag.contains(FORGE_DATA, Tag.TAG_COMPOUND)) {
            CompoundTag now = tag.getCompound(NEO_DATA);
            merge(tag.getCompound(FORGE_DATA), now);
            tag.put(NEO_DATA, now);
            tag.remove(FORGE_DATA);
        }
        if (tag.contains(FORGE_CAPS, Tag.TAG_COMPOUND)) {
            CompoundTag caps = tag.getCompound(FORGE_CAPS);
            CompoundTag attachments = tag.getCompound(ATTACHMENTS);
            if (caps.contains(PLAYER_DATA, Tag.TAG_COMPOUND) && !attachments.contains(PLAYER_DATA)) {
                attachments.put(PLAYER_DATA, caps.getCompound(PLAYER_DATA));
            }
            // Curios 9 的附件和 5.x 的能力存法一样，只是里面的物品还是旧格式：升级器只认新位置，到这里已经跑过了，得自己升
            if (caps.contains(CURIOS, Tag.TAG_COMPOUND) && !attachments.contains(CURIOS)) {
                CompoundTag curios = caps.getCompound(CURIOS);
                for (Tag entry : curios.getList("Curios", Tag.TAG_COMPOUND)) {
                    CompoundTag handler = ((CompoundTag) entry).getCompound("StacksHandler");
                    LegacyItems.upgradeHandler(handler.getCompound("Stacks"));
                    LegacyItems.upgradeHandler(handler.getCompound("Cosmetics"));
                }
                attachments.put(CURIOS, curios);
            }
            if (!attachments.isEmpty()) {
                tag.put(ATTACHMENTS, attachments);
            }
            tag.remove(FORGE_CAPS);
        }
        renameModifiers(tag);
    }

    // 不改的话读档后按新 id 摘了再挂，会叠成两层
    private static void renameModifiers(CompoundTag tag) {
        for (Tag attribute : tag.getList("attributes", Tag.TAG_COMPOUND)) {
            for (Tag modifier : ((CompoundTag) attribute).getList("modifiers", Tag.TAG_COMPOUND)) {
                CompoundTag entry = (CompoundTag) modifier;
                String id = entry.getString("id");
                if (!id.startsWith(UPGRADED_UUID_PREFIX)) {
                    continue;
                }
                ResourceLocation renamed = ECModifierIds.LEGACY.get(id.substring(UPGRADED_UUID_PREFIX.length()));
                if (renamed != null) {
                    entry.putString("id", renamed.toString());
                }
            }
        }
    }

    private static void merge(CompoundTag from, CompoundTag into) {
        for (String key : from.getAllKeys()) {
            Tag value = from.get(key);
            if (!into.contains(key)) {
                into.put(key, value);
            } else if (Player.PERSISTED_NBT_TAG.equals(key) && value instanceof CompoundTag sub
                    && into.get(key) instanceof CompoundTag target) {
                merge(sub, target);
            }
        }
    }
}
