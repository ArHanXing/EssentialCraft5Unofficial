package com.flameforge.essentialcraft5.api;

import com.flameforge.essentialcraft5.item.SoulStoneItem;
import com.flameforge.essentialcraft5.matrix.MatrixRank;
import com.flameforge.essentialcraft5.registry.ECTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 玩家能不能看见 MRU：主手、副手、头盔槽里有 {@link ECTags#MRU_VISION} 标签的物品，或矩阵一阶起拿着绑定自己的灵魂石。
 * 两端都能调，客户端用本地玩家调。
 */
public final class MRUVision {

    private MRUVision() {
    }

    public static boolean canSee(Player player) {
        return grantsVision(player.getMainHandItem())
                || grantsVision(player.getOffhandItem())
                || grantsVision(player.getItemBySlot(EquipmentSlot.HEAD))
                || matrixVision(player);
    }

    /** 矩阵一阶起，主手或副手拿着绑定自己的灵魂石就看得见 MRU；阶随普通同步包发给本人，客户端调也对。 */
    public static boolean matrixVision(Player player) {
        return MatrixRanks.get(player) >= MatrixRank.VISION_RANK
                && (ownSoulStone(player, player.getMainHandItem()) || ownSoulStone(player, player.getOffhandItem()));
    }

    private static boolean ownSoulStone(Player player, ItemStack stack) {
        return stack.getItem() instanceof SoulStoneItem && player.getUUID().equals(SoulStoneItem.getOwner(stack));
    }

    public static boolean grantsVision(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ECTags.MRU_VISION);
    }
}
