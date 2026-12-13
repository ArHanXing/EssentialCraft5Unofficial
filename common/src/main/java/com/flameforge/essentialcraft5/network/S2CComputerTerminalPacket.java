package com.flameforge.essentialcraft5.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// 带名单的只在收到 C2SComputerTerminalPacket.REFRESH 时回，终端关着时一个包都没有；
// 只带状态的在封禁场状态变了时发给穿戴者本人，不随评估每秒发。
public record S2CComputerTerminalPacket(byte fieldState, byte availability, int mruPerSecond, long mruAvailable, int sealedOthers,
                                        boolean detail, List<Entry> entries, ModulePanel modules) {

    public static final int MAX_ENTRIES = 32;
    // 四件 × 每件最多 4 格
    public static final int MAX_MODULES = 16;
    private static final int NAME_MAX = 16;

    public enum FieldState {
        OFF,
        STANDBY,
        RUNNING,
        NO_POWER,
        INCOMPLETE,
        UNAVAILABLE,
        DISABLED_WORLD;

        public static FieldState of(byte b) {
            FieldState[] values = values();
            return b >= 0 && b < values.length ? values[b] : OFF;
        }
    }

    public enum TargetState {
        SEALED,
        SEALED_SHARED,
        CANT_HARM,
        NO_FIGHT,
        NO_PERMISSION,
        EXEMPT_MODE,
        PENDING,
        UNPOWERED;

        public static TargetState of(byte b) {
            TargetState[] values = values();
            return b >= 0 && b < values.length ? values[b] : PENDING;
        }
    }

    public record Entry(String name, byte state, int distance, String other) {
        public Entry {
            name = clip(name);
            other = clip(other);
            distance = Math.max(0, Math.min(255, distance));
        }
    }

    public record ModuleRow(byte part, byte slot, ResourceLocation id, byte status, boolean on, int cooldown) {
        public ModuleRow {
            cooldown = Math.max(0, cooldown);
        }
    }

    public record ModulePanel(boolean fullSet, boolean requireFullSet, byte[] slots, int mruPerSecond, List<ModuleRow> rows) {

        public static final ModulePanel EMPTY = new ModulePanel(false, true, new byte[]{-1, -1, -1, -1}, 0, List.of());

        public ModulePanel {
            slots = slots.length == 4 ? slots.clone() : Arrays.copyOf(slots, 4);
            mruPerSecond = Math.max(0, mruPerSecond);
            rows = List.copyOf(rows.size() > MAX_MODULES ? rows.subList(0, MAX_MODULES) : rows);
        }

        public int slots(int part) {
            return part >= 0 && part < slots.length ? slots[part] : -1;
        }
    }

    public S2CComputerTerminalPacket {
        entries = List.copyOf(entries.size() > MAX_ENTRIES ? entries.subList(0, MAX_ENTRIES) : entries);
        mruPerSecond = Math.max(0, mruPerSecond);
        mruAvailable = Math.max(0L, mruAvailable);
        sealedOthers = Math.max(0, sealedOthers);
        modules = modules == null ? ModulePanel.EMPTY : modules;
    }

    public S2CComputerTerminalPacket(byte fieldState, byte availability, int mruPerSecond, long mruAvailable, int sealedOthers,
                                     boolean detail, List<Entry> entries) {
        this(fieldState, availability, mruPerSecond, mruAvailable, sealedOthers, detail, entries, ModulePanel.EMPTY);
    }

    public static S2CComputerTerminalPacket state(FieldState state, byte availability, int mruPerSecond, long mruAvailable, int sealedOthers) {
        return new S2CComputerTerminalPacket((byte) state.ordinal(), availability, mruPerSecond, mruAvailable, sealedOthers, false, List.of());
    }

    public FieldState state() {
        return FieldState.of(fieldState);
    }

    private static String clip(String text) {
        if (text == null) {
            return "";
        }
        return text.length() > NAME_MAX ? text.substring(0, NAME_MAX) : text;
    }

    public static void encode(S2CComputerTerminalPacket packet, FriendlyByteBuf buf) {
        buf.writeByte(packet.fieldState);
        buf.writeByte(packet.availability);
        buf.writeVarInt(packet.mruPerSecond);
        buf.writeVarLong(packet.mruAvailable);
        buf.writeVarInt(packet.sealedOthers);
        buf.writeBoolean(packet.detail);
        if (packet.detail) {
            buf.writeVarInt(packet.entries.size());
            for (Entry entry : packet.entries) {
                buf.writeUtf(entry.name(), NAME_MAX);
                buf.writeByte(entry.state());
                buf.writeByte(entry.distance());
                buf.writeUtf(entry.other(), NAME_MAX);
            }
            ModulePanel modules = packet.modules;
            buf.writeByte((modules.fullSet() ? 1 : 0) | (modules.requireFullSet() ? 2 : 0));
            for (int part = 0; part < 4; part++) {
                buf.writeByte(modules.slots(part));
            }
            buf.writeVarInt(modules.mruPerSecond());
            buf.writeVarInt(modules.rows().size());
            for (ModuleRow row : modules.rows()) {
                buf.writeByte(row.part());
                buf.writeByte(row.slot());
                buf.writeResourceLocation(row.id());
                buf.writeByte(row.status());
                buf.writeBoolean(row.on());
                buf.writeVarInt(row.cooldown());
            }
        }
    }

    public static S2CComputerTerminalPacket decode(FriendlyByteBuf buf) {
        byte state = buf.readByte();
        byte availability = buf.readByte();
        int perSecond = buf.readVarInt();
        long available = buf.readVarLong();
        int sealed = buf.readVarInt();
        boolean detail = buf.readBoolean();
        List<Entry> entries = new ArrayList<>();
        ModulePanel modules = ModulePanel.EMPTY;
        if (detail) {
            int count = buf.readVarInt();
            if (count < 0 || count > MAX_ENTRIES) {
                throw new IllegalArgumentException("Too many terminal entries: " + count);
            }
            for (int i = 0; i < count; i++) {
                String name = buf.readUtf(NAME_MAX);
                byte entryState = buf.readByte();
                int distance = buf.readUnsignedByte();
                String other = buf.readUtf(NAME_MAX);
                entries.add(new Entry(name, entryState, distance, other));
            }
            int flags = buf.readUnsignedByte();
            byte[] slots = new byte[4];
            for (int part = 0; part < 4; part++) {
                slots[part] = buf.readByte();
            }
            int moduleMru = buf.readVarInt();
            int rowCount = buf.readVarInt();
            if (rowCount < 0 || rowCount > MAX_MODULES) {
                throw new IllegalArgumentException("Too many terminal modules: " + rowCount);
            }
            List<ModuleRow> rows = new ArrayList<>(rowCount);
            for (int i = 0; i < rowCount; i++) {
                rows.add(new ModuleRow(buf.readByte(), buf.readByte(), buf.readResourceLocation(), buf.readByte(), buf.readBoolean(), buf.readVarInt()));
            }
            modules = new ModulePanel((flags & 1) != 0, (flags & 2) != 0, slots, moduleMru, rows);
        }
        return new S2CComputerTerminalPacket(state, availability, perSecond, available, sealed, detail, entries, modules);
    }
}
