package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.ItemFilters;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.registry.ECLogistics;
import net.minecraft.core.NonNullList;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// 原作的按钮包只认客户端报上来的界面类名、往主手任意物品写三个布尔值，这里服务端先查手上确实是高级过滤器；标签候选也由服务端按样本算。
// 开关和每格选中的标签用 DataSlot 同步：从副手打开时客户端那件过滤器的 NBT 在界面开着期间不会更新，不能靠读它
public class FilterMenu extends HeldItemMenu {

    public static final int GRID_X = 62;
    public static final int GRID_Y = 17;
    public static final int BUTTON_FLAG = 0;
    public static final int BUTTON_NEXT_TAG = 16;
    public static final int BUTTON_PREV_TAG = 32;

    private final SimpleContainer samples = new SimpleContainer(ItemFilters.SLOTS);
    private final boolean advanced;

    private int syncedFlags;
    private final int[] syncedTags = new int[ItemFilters.SLOTS];

    // commit 每次都换新对象，所以按对象身份比，身份不变就不用重算
    @Nullable
    private Object syncSource;
    private int syncGeneration;
    private boolean syncValid;
    private int serverFlags;
    private final int[] serverTags = new int[ItemFilters.SLOTS];

    @Nullable
    private ItemFilters.Flag pendingFlag;
    private boolean pendingFlagValue;
    private int pendingTagSlot = -1;
    @Nullable
    private TagKey<Item> pendingTag;

    public FilterMenu(int id, Inventory inventory, FriendlyByteBuf buf) {
        this(id, inventory, HeldItemMenu.readHand(buf));
    }

    public FilterMenu(int id, Inventory inventory, InteractionHand hand) {
        super(ECLogistics.FILTER_MENU.get(), id, inventory, hand);
        NonNullList<ItemStack> saved = ItemFilters.samples(held());
        for (int i = 0; i < ItemFilters.SLOTS; i++) {
            samples.setItem(i, saved.get(i));
            addSlot(new GhostSlot(samples, i, GRID_X + i % 3 * 18, GRID_Y + i / 3 * 18, ItemFilters::canBeSample));
        }
        addPlayerInventory(inventory, 8, 84);
        this.advanced = ItemFilters.isAdvanced(held());
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                refreshServerSync();
                return serverFlags;
            }

            @Override
            public void set(int value) {
                syncedFlags = value;
            }
        });
        for (int i = 0; i < ItemFilters.SLOTS; i++) {
            int slot = i;
            addDataSlot(new DataSlot() {
                @Override
                public int get() {
                    refreshServerSync();
                    return serverTags[slot];
                }

                @Override
                public void set(int value) {
                    syncedTags[slot] = value;
                }
            });
        }
    }

    public ItemStack sample(int i) {
        return samples.getItem(i);
    }

    public boolean isAdvanced() {
        return advanced;
    }

    public boolean flagOn(ItemFilters.Flag flag) {
        if (isClientSide()) {
            return (syncedFlags & 1 << flag.ordinal()) != 0;
        }
        return ItemFilters.flag(held(), flag);
    }

    @Nullable
    public TagKey<Item> selectedTag(int i) {
        if (i < 0 || i >= ItemFilters.SLOTS) {
            return null;
        }
        if (!isClientSide()) {
            return ItemFilters.effectiveTag(held(), i);
        }
        return decodeTag(samples.getItem(i), syncedTags[i]);
    }

    // 两端各自按样本查候选表，所以同步的只是一个小整数
    public static int encodeTag(ItemStack sample, @Nullable TagKey<Item> tag) {
        return tagIndex(ItemFilters.tagChoices(sample), tag);
    }

    @Nullable
    public static TagKey<Item> decodeTag(ItemStack sample, int index) {
        List<TagKey<Item>> choices = ItemFilters.tagChoices(sample);
        return index > 0 && index <= choices.size() ? choices.get(index - 1) : null;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (player.level().isClientSide || !advanced || !ItemFilters.isAdvanced(held())) {
            return false;
        }
        ItemFilters.Flag[] flags = ItemFilters.Flag.values();
        if (id >= BUTTON_FLAG && id < BUTTON_FLAG + flags.length) {
            ItemFilters.Flag flag = flags[id - BUTTON_FLAG];
            pendingFlag = flag;
            pendingFlagValue = !ItemFilters.flag(held(), flag);
            try {
                return commit();
            } finally {
                pendingFlag = null;
            }
        }
        int slot;
        int step;
        if (id >= BUTTON_NEXT_TAG && id < BUTTON_NEXT_TAG + ItemFilters.SLOTS) {
            slot = id - BUTTON_NEXT_TAG;
            step = 1;
        } else if (id >= BUTTON_PREV_TAG && id < BUTTON_PREV_TAG + ItemFilters.SLOTS) {
            slot = id - BUTTON_PREV_TAG;
            step = -1;
        } else {
            return false;
        }
        ItemStack held = held();
        if (!ItemFilters.flag(held, ItemFilters.Flag.MATCH_TAGS)) {
            return false;
        }
        ItemStack sample = ItemFilters.samples(held).get(slot);
        List<TagKey<Item>> choices = ItemFilters.tagChoices(sample);
        if (choices.isEmpty()) {
            return false;
        }
        int current = tagIndex(choices, ItemFilters.effectiveTag(held, slot));
        int next = Math.floorMod(current + step, choices.size() + 1);
        pendingTagSlot = slot;
        pendingTag = next == 0 ? null : choices.get(next - 1);
        try {
            return commit();
        } finally {
            pendingTagSlot = -1;
            pendingTag = null;
        }
    }

    @Override
    protected boolean saveTo(ItemStack held) {
        List<ItemStack> list = new ArrayList<>(ItemFilters.SLOTS);
        for (int i = 0; i < ItemFilters.SLOTS; i++) {
            list.add(samples.getItem(i));
        }
        if (!ItemFilters.setSamples(held, list)) {
            return false;
        }
        if (pendingFlag != null) {
            ItemFilters.setFlag(held, pendingFlag, pendingFlagValue);
        }
        return pendingTagSlot < 0 || ItemFilters.setSampleTag(held, pendingTagSlot, pendingTag);
    }

    private boolean isClientSide() {
        return playerInventory.player.level().isClientSide;
    }

    // DataSlot 每刻都会问一遍，所以只在手上过滤器的数据换了或标签重载过才重算。
    // /reload 后标签成员和候选表排序会变而数据对象不变，不跟着重算的话客户端按新候选表解旧序号，角标和提示会写成别的标签
    private void refreshServerSync() {
        if (isClientSide()) {
            return;
        }
        ItemStack held = held();
        Object tag = StackData.identity(held);
        int generation = tagGeneration;
        if (syncValid && tag == syncSource && generation == syncGeneration) {
            return;
        }
        syncSource = tag;
        syncGeneration = generation;
        syncValid = true;
        int bits = 0;
        for (ItemFilters.Flag flag : ItemFilters.Flag.values()) {
            if (ItemFilters.flag(held, flag)) {
                bits |= 1 << flag.ordinal();
            }
        }
        serverFlags = bits;
        NonNullList<ItemStack> saved = ItemFilters.samples(held);
        for (int i = 0; i < ItemFilters.SLOTS; i++) {
            serverTags[i] = encodeTag(saved.get(i), ItemFilters.effectiveTag(held, i));
        }
    }

    private static int tagIndex(List<TagKey<Item>> choices, @Nullable TagKey<Item> tag) {
        return tag == null ? 0 : choices.indexOf(tag) + 1;
    }

    // 服务端线程、客户端渲染线程都会改，单人里两边共用这一个数，多算一次没关系
    private static volatile int tagGeneration;

    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class FilterTagEvents {

        private FilterTagEvents() {
        }

        @SubscribeEvent
        public static void onFilterTagsUpdated(TagsUpdatedEvent event) {
            tagGeneration++;
        }
    }
}
