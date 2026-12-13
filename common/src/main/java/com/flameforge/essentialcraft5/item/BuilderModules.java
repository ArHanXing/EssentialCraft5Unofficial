package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.registry.ECBuilder;
import com.flameforge.essentialcraft5.util.ECItemEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

// 同一种只装一块，块数不超过这一档的槽数，回收一阶装不上；读数时只认生效的，NBT 被手改成重复、超槽数的，多出来的不生效，认不得的注册名留在 NBT 里不动。
// 拆时先删 NBT、同一刻给一块新的，列表里出现几次都一起删、只给一块：模块只在 NBT 里存一份，删了才给，不会复制。
// 施工中不许拆装：拆由 removeFromHand 拦；装要把魔杖拿进工作台，正在做的那一单认的是手里那个物品对象，拿走就停了。
// 换模式、升二阶、升格三阶都整份抄 NBT，模块跟着走；升档槽数只多不少。
public final class BuilderModules {

    public static final String TAG = "builder_modules";
    public static final String TAG_OFF = "builder_modules_off";

    // 序号就是拆模块包里的 a，只能往后追加，不能改顺序
    public enum Kind {
        RANGE("range", BuilderTier.PAVER),
        HASTE("haste", BuilderTier.PAVER),
        EFFICIENCY("efficiency", BuilderTier.PAVER),
        REACH("reach", BuilderTier.PAVER),
        MIX("mix", BuilderTier.PAVER),
        SALVAGE("salvage", BuilderTier.BUILDER);

        private final String id;
        private final BuilderTier minTier;

        Kind(String id, BuilderTier minTier) {
            this.id = id;
            this.minTier = minTier;
        }

        public String id() {
            return id;
        }

        public ResourceLocation registryName() {
            return EssentialCraft5.id("builder_module_" + id);
        }

        public boolean fits(BuilderTier tier) {
            return tier.level() >= minTier.level();
        }

        public ItemStack newItem() {
            return new ItemStack(ECBuilder.module(this));
        }

        @Nullable
        public static Kind byName(@Nullable ResourceLocation name) {
            if (name == null) {
                return null;
            }
            for (Kind kind : values()) {
                if (kind.registryName().equals(name)) {
                    return kind;
                }
            }
            return null;
        }

        @Nullable
        public static Kind byIndex(int index) {
            Kind[] all = values();
            return index >= 0 && index < all.length ? all[index] : null;
        }
    }

    public enum Check {
        OK,
        NOT_WAND,
        STACKED,
        TIER,
        DUPLICATE,
        FULL
    }

    public enum RemoveResult {
        OK,
        // 死亡界面里给的模块会掉在死的地方，不拆
        UNAVAILABLE,
        NOT_WAND,
        BAD_MODULE,
        BUSY,
        NOT_INSTALLED
    }

    private BuilderModules() {
    }

    public static List<String> raw(ItemStack wand) {
        CompoundTag tag = StackData.peekOrNull(wand);
        if (tag == null || !tag.contains(TAG, Tag.TAG_LIST)) {
            return List.of();
        }
        ListTag list = tag.getList(TAG, Tag.TAG_STRING);
        List<String> out = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            out.add(list.getString(i));
        }
        return out;
    }

    public static List<Kind> installed(ItemStack wand) {
        List<String> raw = raw(wand);
        if (raw.isEmpty()) {
            return List.of();
        }
        Set<Kind> seen = EnumSet.noneOf(Kind.class);
        List<Kind> out = new ArrayList<>(raw.size());
        for (String name : raw) {
            Kind kind = Kind.byName(ResourceLocation.tryParse(name));
            if (kind != null && seen.add(kind)) {
                out.add(kind);
            }
        }
        return Collections.unmodifiableList(out);
    }

    public static List<Kind> slotted(ItemStack wand) {
        if (BuilderMode.of(wand) == null) {
            return List.of();
        }
        List<Kind> installed = installed(wand);
        if (installed.isEmpty()) {
            return List.of();
        }
        BuilderTier tier = BuilderTier.of(wand);
        List<Kind> out = new ArrayList<>(installed.size());
        for (Kind kind : installed) {
            if (out.size() >= tier.moduleSlots()) {
                break;
            }
            if (kind.fits(tier)) {
                out.add(kind);
            }
        }
        return Collections.unmodifiableList(out);
    }

    public static List<Kind> active(ItemStack wand) {
        List<Kind> slotted = slotted(wand);
        if (slotted.isEmpty()) {
            return slotted;
        }
        Set<Kind> off = disabled(wand);
        if (off.isEmpty()) {
            return slotted;
        }
        List<Kind> out = new ArrayList<>(slotted.size());
        for (Kind kind : slotted) {
            if (!off.contains(kind)) {
                out.add(kind);
            }
        }
        return Collections.unmodifiableList(out);
    }

    public static Set<Kind> disabled(ItemStack wand) {
        CompoundTag tag = StackData.peekOrNull(wand);
        if (tag == null || !tag.contains(TAG_OFF, Tag.TAG_LIST)) {
            return Set.of();
        }
        ListTag list = tag.getList(TAG_OFF, Tag.TAG_STRING);
        Set<Kind> out = EnumSet.noneOf(Kind.class);
        // 手改 NBT 塞一长串也只看前面几项（客户端每刻都会读）
        for (int i = 0; i < Math.min(list.size(), Kind.values().length * 4); i++) {
            Kind kind = Kind.byName(ResourceLocation.tryParse(list.getString(i)));
            if (kind != null) {
                out.add(kind);
            }
        }
        return out;
    }

    public static void setEnabled(ItemStack wand, Kind kind, boolean enabled) {
        String name = kind.registryName().toString();
        StackData.edit(wand, tag -> {
            ListTag list = tag.contains(TAG_OFF, Tag.TAG_LIST) ? tag.getList(TAG_OFF, Tag.TAG_STRING) : new ListTag();
            for (int i = list.size() - 1; i >= 0; i--) {
                if (name.equals(list.getString(i))) {
                    list.remove(i);
                }
            }
            if (!enabled) {
                list.add(StringTag.valueOf(name));
            }
            if (list.isEmpty()) {
                tag.remove(TAG_OFF);
            } else {
                tag.put(TAG_OFF, list);
            }
        });
    }

    public static boolean has(ItemStack wand, Kind kind) {
        return active(wand).contains(kind);
    }

    public static Check check(ItemStack wand, Kind kind) {
        if (BuilderMode.of(wand) == null) {
            return Check.NOT_WAND;
        }
        if (wand.getCount() != 1) {
            return Check.STACKED;
        }
        BuilderTier tier = BuilderTier.of(wand);
        if (!kind.fits(tier)) {
            return Check.TIER;
        }
        List<Kind> installed = installed(wand);
        if (installed.contains(kind)) {
            return Check.DUPLICATE;
        }
        if (installed.size() >= tier.moduleSlots()) {
            return Check.FULL;
        }
        return Check.OK;
    }

    public static ItemStack install(ItemStack wand, Kind kind) {
        if (check(wand, kind) != Check.OK) {
            return ItemStack.EMPTY;
        }
        ItemStack out = wand.copyWithCount(1);
        StackData.edit(out, tag -> {
            ListTag list = tag.contains(TAG, Tag.TAG_LIST) ? tag.getList(TAG, Tag.TAG_STRING) : new ListTag();
            list.add(StringTag.valueOf(kind.registryName().toString()));
            tag.put(TAG, list);
        });
        return out;
    }

    public static boolean remove(ItemStack wand, Kind kind) {
        CompoundTag before = StackData.peekOrNull(wand);
        if (before == null || !before.contains(TAG, Tag.TAG_LIST)) {
            return false;
        }
        String name = kind.registryName().toString();
        boolean removed = before.getList(TAG, Tag.TAG_STRING).stream().anyMatch(t -> name.equals(t.getAsString()));
        StackData.edit(wand, tag -> {
            ListTag list = tag.getList(TAG, Tag.TAG_STRING);
            list.removeIf(t -> name.equals(t.getAsString()));
            if (list.isEmpty()) {
                tag.remove(TAG);
            }
        });
        if (removed && StackData.peek(wand).contains(TAG_OFF, Tag.TAG_LIST)) {
            // 拆下的那块停没停用都不再记着（再装上时是开着的）
            setEnabled(wand, kind, true);
        }
        return removed;
    }

    public static RemoveResult toggleFromHand(ServerPlayer player, InteractionHand hand, int index, boolean enabled) {
        if (!player.isAlive() || player.isSpectator()) {
            return RemoveResult.UNAVAILABLE;
        }
        ItemStack wand = player.getItemInHand(hand);
        if (BuilderMode.of(wand) == null) {
            return RemoveResult.NOT_WAND;
        }
        Kind kind = Kind.byIndex(index);
        if (kind == null) {
            return RemoveResult.BAD_MODULE;
        }
        if (BuilderJobs.isRunning(player.getUUID())) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.panel_busy"));
            return RemoveResult.BUSY;
        }
        if (!slotted(wand).contains(kind)) {
            return RemoveResult.NOT_INSTALLED;
        }
        setEnabled(wand, kind, enabled);
        MagicalBuilderItem.tell(player, Component.translatable(enabled ? "message.essentialcraft5.builder.module_on" : "message.essentialcraft5.builder.module_off",
                kind.newItem().getHoverName()));
        return RemoveResult.OK;
    }

    public static RemoveResult removeFromHand(ServerPlayer player, InteractionHand hand, int index) {
        if (!player.isAlive() || player.isSpectator()) {
            return RemoveResult.UNAVAILABLE;
        }
        ItemStack wand = player.getItemInHand(hand);
        if (BuilderMode.of(wand) == null) {
            return RemoveResult.NOT_WAND;
        }
        Kind kind = Kind.byIndex(index);
        if (kind == null) {
            return RemoveResult.BAD_MODULE;
        }
        if (BuilderJobs.isRunning(player.getUUID())) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.module_busy"));
            return RemoveResult.BUSY;
        }
        if (!remove(wand, kind)) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.module_missing",
                    kind.newItem().getHoverName()));
            return RemoveResult.NOT_INSTALLED;
        }
        ItemStack given = kind.newItem();
        Component name = given.getHoverName();
        ECItemEntities.giveOrDrop(player, given);
        MagicalBuilderItem.tell(player, Component.translatable("message.essentialcraft5.builder.module_removed", name));
        return RemoveResult.OK;
    }
}
