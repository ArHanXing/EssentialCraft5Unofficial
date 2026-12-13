package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.blockentity.MRUConverterBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MRUConverterBlockEntity.ConverterTier;
import com.flameforge.essentialcraft5.blockentity.MRUConverterBlockEntity.Mode;
import com.flameforge.essentialcraft5.blockentity.MRUConverterBlockEntity.Status;
import com.flameforge.essentialcraft5.block.MRUConverterBlock;
import com.flameforge.essentialcraft5.registry.ECConverters;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntSupplier;

// 植物魔法装没装用这里同步的标志，客户端不自己查。
// 客户端菜单的档位从打开时坐标后面的一个字节读；只写了坐标时按客户端世界里那一格的方块定
public class MRUConverterMenu extends MachineMenu {

    public static final int EXTRA_STATUS = 0;
    public static final int EXTRA_MODE = 1;
    public static final int EXTRA_FLAGS = 2;
    public static final int EXTRA_RECENT = 3;
    public static final int EXTRA_BUFFER = 5;
    public static final int EXTRA_BUFFER_CAP = 7;
    public static final int EXTRA_QUOTA = 9;
    public static final int EXTRA_MRU_PER_TICK = 11;
    private static final int EXTRA_COUNT = 13;

    public static final int FLAG_BOTANIA = 1;
    public static final int FLAG_ENERGY = 2;
    public static final int FLAG_MANA = 4;

    public static final int GEM_X = 112;
    public static final int GEM_Y = 23;

    @Nullable
    private final MRUConverterBlockEntity converter;
    private final ConverterTier tier;

    public MRUConverterMenu(int id, Inventory playerInventory, MRUConverterBlockEntity be) {
        this(id, playerInventory, be.getBlockPos(), be.tier(), be.getInventory(), MachineData.server(be, extras(be)), be);
    }

    public MRUConverterMenu(int id, Inventory playerInventory, FriendlyByteBuf buf) {
        this(id, playerInventory, buf.readBlockPos(), buf);
    }

    private MRUConverterMenu(int id, Inventory playerInventory, BlockPos pos, FriendlyByteBuf buf) {
        this(id, playerInventory, pos, clientTier(buf, playerInventory, pos), null, MachineData.client(EXTRA_COUNT), null);
    }

    private MRUConverterMenu(int id, Inventory playerInventory, BlockPos pos, ConverterTier tier, @Nullable IItemHandler handler,
                             MachineData data, @Nullable MRUConverterBlockEntity be) {
        super(ECConverters.MRU_CONVERTER_MENU.get(), id, playerInventory, pos, data, tier.block(), be);
        this.converter = be;
        this.tier = tier;
        if (tier.slots() > 0) {
            IItemHandler slots = handler != null ? handler : clientHandler(tier.slots(), MRUConverterBlockEntity::slotRule);
            addMachineSlot(FilteredSlot.boundGem(slots, MRUConverterBlockEntity.SLOT_GEM, GEM_X, GEM_Y));
        }
        addPlayerInventory(playerInventory);
    }

    private static ConverterTier clientTier(FriendlyByteBuf buf, Inventory inventory, BlockPos pos) {
        if (buf.isReadable()) {
            return ConverterTier.byId(buf.readByte());
        }
        return inventory.player.level().getBlockState(pos).getBlock() instanceof MRUConverterBlock block ? block.tier() : ConverterTier.BASIC;
    }

    private static IntSupplier[] extras(MRUConverterBlockEntity be) {
        List<IntSupplier> list = new ArrayList<>();
        list.add(() -> be.status().ordinal());
        list.add(() -> be.mode().ordinal());
        list.add(be::menuFlags);
        Collections.addAll(list, MachineData.wide(be::recentOutput));
        Collections.addAll(list, MachineData.wide(be::buffer));
        Collections.addAll(list, MachineData.wide(be::bufferCap));
        Collections.addAll(list, MachineData.wide(be::outputQuota));
        Collections.addAll(list, MachineData.wide(be::perTick));
        return list.toArray(IntSupplier[]::new);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (converter == null || !(player instanceof ServerPlayer)) {
            return false;
        }
        Mode mode = Mode.byId(id);
        return mode != null && converter.setMode(mode);
    }

    public ConverterTier tier() {
        return tier;
    }

    public Status status() {
        return Status.byId(data.extra(EXTRA_STATUS));
    }

    public Mode mode() {
        Mode mode = Mode.byId(data.extra(EXTRA_MODE));
        return mode == null ? Mode.ENERGY : mode;
    }

    public boolean botaniaAvailable() {
        return (data.extra(EXTRA_FLAGS) & FLAG_BOTANIA) != 0;
    }

    public boolean modeUsable(Mode which) {
        int flags = data.extra(EXTRA_FLAGS);
        return which == Mode.ENERGY ? (flags & FLAG_ENERGY) != 0 : (flags & FLAG_MANA) != 0 && (flags & FLAG_BOTANIA) != 0;
    }

    public boolean modeOff(Mode which) {
        int flags = data.extra(EXTRA_FLAGS);
        return (flags & (which == Mode.ENERGY ? FLAG_ENERGY : FLAG_MANA)) == 0;
    }

    public int recentOutput() {
        return data.extraWide(EXTRA_RECENT);
    }

    public int buffer() {
        return data.extraWide(EXTRA_BUFFER);
    }

    public int bufferCap() {
        return data.extraWide(EXTRA_BUFFER_CAP);
    }

    public int quota() {
        return data.extraWide(EXTRA_QUOTA);
    }

    public int mruPerTick() {
        return data.extraWide(EXTRA_MRU_PER_TICK);
    }
}
