package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.blockentity.PotionSpreaderBlockEntity;
import com.flameforge.essentialcraft5.registry.ECDevices;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntSupplier;

// 槽位坐标照搬原作 ContainerPotionSpreader。
// 效果的数字 id 就是原版网络包同步效果用的那个，Forge 会把服务端的 id 表同步给客户端
public class PotionSpreaderMenu extends MachineMenu {

    public static final int SYNCED_EFFECTS = 4;
    private static final int EXTRA_COLOR = 0;
    private static final int EXTRA_USES = 2;
    private static final int EXTRA_MAX_USES = 3;
    private static final int EXTRA_EFFECT_COUNT = 4;
    private static final int EXTRA_FIRST_EFFECT = 5;
    private static final int EXTRA_COUNT = EXTRA_FIRST_EFFECT + SYNCED_EFFECTS * 3;

    public PotionSpreaderMenu(int id, Inventory playerInventory, PotionSpreaderBlockEntity be) {
        this(id, playerInventory, be.getBlockPos(), be.getInventory(), serverData(be), be);
    }

    public PotionSpreaderMenu(int id, Inventory playerInventory, FriendlyByteBuf buf) {
        this(id, playerInventory, buf.readBlockPos(),
                clientHandler(PotionSpreaderBlockEntity.SLOTS, PotionSpreaderBlockEntity::slotRule),
                MachineData.client(EXTRA_COUNT), null);
    }

    private PotionSpreaderMenu(int id, Inventory playerInventory, BlockPos pos, IItemHandler handler, MachineData data,
                               @Nullable PotionSpreaderBlockEntity be) {
        super(ECDevices.POTION_SPREADER_MENU.get(), id, playerInventory, pos, data, ECDevices.POTION_SPREADER.get(), be);
        addMachineSlot(FilteredSlot.boundGem(handler, PotionSpreaderBlockEntity.SLOT_GEM, 155, 23));
        // 原作的添加顺序：外层列、内层行，槽号 = 列 + 行 × 4 + 1
        for (int col = 0; col < 4; col++) {
            for (int row = 0; row < 2; row++) {
                addMachineSlot(new SlotItemHandler(handler, PotionSpreaderBlockEntity.FIRST_POTION + col + row * 4,
                        26 + col * 18, 23 + row * 18));
            }
        }
        addPlayerInventory(playerInventory);
    }

    private static MachineData serverData(PotionSpreaderBlockEntity be) {
        List<IntSupplier> extras = new ArrayList<>(List.of(MachineData.wide(be::potionColor)));
        extras.add(be::usesLeft);
        extras.add(be::maxUses);
        extras.add(() -> be.loadedEffects().size());
        for (int i = 0; i < SYNCED_EFFECTS; i++) {
            int index = i;
            extras.add(() -> {
                MobEffectInstance effect = be.loadedEffect(index);
                return effect == null ? -1 : BuiltInRegistries.MOB_EFFECT.getId(effect.getEffect().value());
            });
            extras.add(() -> {
                MobEffectInstance effect = be.loadedEffect(index);
                return effect == null ? 0 : Math.min(effect.getAmplifier(), Short.MAX_VALUE);
            });
            extras.add(() -> {
                MobEffectInstance effect = be.loadedEffect(index);
                return effect == null ? 0 : Math.min(effect.getDuration() / 20, Short.MAX_VALUE);
            });
        }
        return MachineData.server(be, extras.toArray(IntSupplier[]::new));
    }

    public int color() {
        return data.extraWide(EXTRA_COLOR);
    }

    public boolean loaded() {
        return effectCount() > 0;
    }

    public int usesLeft() {
        return data.extra(EXTRA_USES);
    }

    public int maxUses() {
        return data.extra(EXTRA_MAX_USES);
    }

    public int effectCount() {
        return data.extra(EXTRA_EFFECT_COUNT);
    }

    @Nullable
    public MobEffectInstance effect(int i) {
        if (i >= SYNCED_EFFECTS || i >= effectCount()) {
            return null;
        }
        int base = EXTRA_FIRST_EFFECT + i * 3;
        Optional<Holder.Reference<MobEffect>> effect = BuiltInRegistries.MOB_EFFECT.getHolder(data.extra(base));
        if (effect.isEmpty()) {
            return null;
        }
        return new MobEffectInstance(effect.get(), data.extra(base + 2) * 20, data.extra(base + 1));
    }
}
