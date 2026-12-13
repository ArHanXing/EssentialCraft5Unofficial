package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.api.CorruptionEffects;
import com.flameforge.essentialcraft5.blockentity.PlayerPentacleBlockEntity;
import com.flameforge.essentialcraft5.registry.ECPentacle;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntSupplier;

// 按效果本身的序号治、不按身上第几个，效果列表同步有延迟时也不会治错。
// 免费治只认服务端的 isCreative()：原作按钮包里带着客户端自报的 isCreative，能免费清效果。按钮号在包里是一个字节，不能超过 127
public class PlayerPentacleMenu extends MachineMenu {

    public static final int BUTTON_CURE = 0;
    public static final int BUTTON_CURE_FREE = 32;
    public static final int MAX_EFFECTS = CorruptionEffects.ALL.size();

    // 按 short 同步，−1 也能传，加 1 只为读着清楚
    public static final int EXTRA_TIER = 0;
    public static final int EXTRA_ESPE = 1;
    private static final int EXTRA_COUNT = 3;

    @Nullable
    private final PlayerPentacleBlockEntity pentacle;

    public PlayerPentacleMenu(int id, Inventory playerInventory, PlayerPentacleBlockEntity be) {
        super(ECPentacle.PLAYER_PENTACLE_MENU.get(), id, playerInventory, be.getBlockPos(), serverData(be),
                ECPentacle.PLAYER_PENTACLE.get(), be);
        this.pentacle = be;
    }

    public PlayerPentacleMenu(int id, Inventory playerInventory, FriendlyByteBuf buf) {
        super(ECPentacle.PLAYER_PENTACLE_MENU.get(), id, playerInventory, buf.readBlockPos(), MachineData.client(EXTRA_COUNT),
                ECPentacle.PLAYER_PENTACLE.get(), null);
        this.pentacle = null;
    }

    private static MachineData serverData(PlayerPentacleBlockEntity be) {
        IntSupplier[] espe = MachineData.wide(be::effectiveESPE);
        return MachineData.server(be, () -> be.getTier() + 1, espe[0], espe[1]);
    }

    @Nullable
    public PlayerPentacleBlockEntity pentacle() {
        return pentacle;
    }

    public int tier() {
        return data.extra(EXTRA_TIER) - 1;
    }

    /** 能用的 ESPE（已经乘过 0.36） */
    public int effectiveESPE() {
        return data.extraWide(EXTRA_ESPE);
    }

    public static boolean isValidButton(int id) {
        return id >= BUTTON_CURE && id < BUTTON_CURE + MAX_EFFECTS || id >= BUTTON_CURE_FREE && id < BUTTON_CURE_FREE + MAX_EFFECTS;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(player instanceof ServerPlayer serverPlayer) || pentacle == null || pentacle.isRemoved()) {
            return false;
        }
        // 原版 handleContainerButtonClick 已经查过 stillValid，这里再查一遍（直接调用时也安全）
        if (!isValidButton(id) || !stillValid(serverPlayer)) {
            return false;
        }
        boolean free = id >= BUTTON_CURE_FREE;
        if (free && !serverPlayer.isCreative()) {
            return false;
        }
        CorruptionEffects.Effect effect = CorruptionEffects.byIndex(free ? id - BUTTON_CURE_FREE : id - BUTTON_CURE);
        return pentacle.cure(serverPlayer, effect, free);
    }
}
