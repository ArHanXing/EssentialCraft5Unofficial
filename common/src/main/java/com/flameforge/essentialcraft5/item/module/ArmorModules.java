package com.flameforge.essentialcraft5.item.module;

import com.flameforge.essentialcraft5.data.StackData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// 下标就是格子号（终端包里的 slot），拆掉一块后面的往前挪；认不出的 id（模块被删掉了）照留、不生效、能拆，拆了什么都不给。
// 拆是先删 NBT、同一刻把模块物品给玩家，不会复制；停用的模块装不上，已经装着的照样能拆。
public final class ArmorModules {

    public static final String TAG = "essentialcraft5:modules";
    private static final String KEY_ID = "id";
    private static final String KEY_ON = "on";
    public static final ResourceLocation UNKNOWN_ID = ResourceLocation.fromNamespaceAndPath("essentialcraft5", "unknown_module");

    private static final Map<ResourceLocation, ModuleType> TYPES = new LinkedHashMap<>();
    // 运行中不能再造新物品，测试只能拿现成的物品临时当模块
    private static final Map<Item, ModuleType> TEST_ITEMS = new LinkedHashMap<>();

    // 只往末尾加
    public enum InstallCheck {
        OK,
        NOT_MODULAR,
        NOT_MODULE,
        WRONG_PART,
        FULL,
        DUPLICATE,
        STACKED,
        DISABLED
    }

    public record Installed(int slot, ResourceLocation id, boolean on) {

        @Nullable
        public ModuleType type() {
            return get(id);
        }
    }

    private ArmorModules() {
    }

    // 只在模组构造阶段调，之后只读；同一个 id 登记两次直接报错
    public static synchronized ModuleType register(ModuleType type) {
        if (TYPES.putIfAbsent(type.id(), type) != null) {
            throw new IllegalStateException("模块登记重复：" + type.id());
        }
        return type;
    }

    @Nullable
    public static ModuleType get(@Nullable ResourceLocation id) {
        return id == null ? null : TYPES.get(id);
    }

    public static Collection<ModuleType> all() {
        return Collections.unmodifiableCollection(TYPES.values());
    }

    @Nullable
    public static ModuleType moduleOf(ItemStack stack) {
        if (stack.getItem() instanceof ArmorModuleItem item) {
            return get(item.moduleType().id()) == item.moduleType() ? item.moduleType() : null;
        }
        return TEST_ITEMS.isEmpty() ? null : TEST_ITEMS.get(stack.getItem());
    }

    // type 的 id 必须是 item 的注册名，拆下来按 id 还的就是它。
    // 在 @BeforeBatch 登记、@AfterBatch 用 unregisterForTest 撤掉
    public static synchronized void registerForTest(ModuleType type, Item item) {
        ModuleType existing = TYPES.get(type.id());
        if (existing != null && existing != type) {
            throw new IllegalStateException("测试模块和已登记的模块撞名：" + type.id());
        }
        TYPES.put(type.id(), type);
        TEST_ITEMS.put(item, type);
    }

    public static synchronized void unregisterForTest(ModuleType type) {
        TYPES.remove(type.id(), type);
        TEST_ITEMS.values().removeIf(type::equals);
    }

    @Nullable
    public static ArmorItem.Type partOf(ItemStack armor) {
        return armor.getItem() instanceof ArmorItem item ? item.getType() : null;
    }

    public static int slots(ItemStack armor) {
        if (armor.getItem() instanceof IModularArmor modular && armor.getItem() instanceof ArmorItem) {
            return Math.max(0, Math.min(ModuleConfig.MAX_SLOTS, modular.moduleSlots(armor)));
        }
        return 0;
    }

    public static List<Installed> installed(ItemStack armor) {
        CompoundTag tag = StackData.peekOrNull(armor);
        if (tag == null || !tag.contains(TAG, Tag.TAG_LIST)) {
            return List.of();
        }
        ListTag list = tag.getList(TAG, Tag.TAG_COMPOUND);
        List<Installed> out = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            ResourceLocation id = ResourceLocation.tryParse(entry.getString(KEY_ID));
            if (id == null) {
                id = UNKNOWN_ID;
            }
            ModuleType type = get(id);
            boolean on = !entry.contains(KEY_ON) || entry.getBoolean(KEY_ON) || (type != null && !type.toggleable());
            out.add(new Installed(i, id, on));
        }
        return out;
    }

    public static boolean has(ItemStack armor, ModuleType type) {
        for (Installed installed : installed(armor)) {
            if (installed.id().equals(type.id())) {
                return true;
            }
        }
        return false;
    }

    public static int count(ItemStack armor) {
        CompoundTag tag = StackData.peekOrNull(armor);
        return tag == null || !tag.contains(TAG, Tag.TAG_LIST) ? 0 : tag.getList(TAG, Tag.TAG_COMPOUND).size();
    }

    public static InstallCheck check(ItemStack armor, ItemStack module) {
        ModuleType type = moduleOf(module);
        return type == null ? InstallCheck.NOT_MODULE : check(armor, type);
    }

    public static InstallCheck check(ItemStack armor, ModuleType type) {
        ArmorItem.Type part = partOf(armor);
        if (part == null || !(armor.getItem() instanceof IModularArmor)) {
            return InstallCheck.NOT_MODULAR;
        }
        if (armor.getCount() != 1) {
            return InstallCheck.STACKED;
        }
        if (!type.fits(part)) {
            return InstallCheck.WRONG_PART;
        }
        if (ModuleConfig.isDisabled(type.id())) {
            return InstallCheck.DISABLED;
        }
        if (has(armor, type)) {
            return InstallCheck.DUPLICATE;
        }
        if (count(armor) >= slots(armor)) {
            return InstallCheck.FULL;
        }
        return InstallCheck.OK;
    }

    public static ItemStack install(ItemStack armor, ModuleType type) {
        if (check(armor, type) != InstallCheck.OK) {
            return ItemStack.EMPTY;
        }
        ItemStack out = armor.copyWithCount(1);
        StackData.edit(out, tag -> {
            ListTag list = tag.contains(TAG, Tag.TAG_LIST) ? tag.getList(TAG, Tag.TAG_COMPOUND) : new ListTag();
            CompoundTag entry = new CompoundTag();
            entry.putString(KEY_ID, type.id().toString());
            entry.putBoolean(KEY_ON, true);
            list.add(entry);
            tag.put(TAG, list);
        });
        return out;
    }

    // 下面都直接改这件，调用方负责它是谁的

    public static boolean setOn(ItemStack armor, int slot, boolean on) {
        CompoundTag tag = StackData.peekOrNull(armor);
        if (tag == null || !tag.contains(TAG, Tag.TAG_LIST)) {
            return false;
        }
        ListTag list = tag.getList(TAG, Tag.TAG_COMPOUND);
        if (slot < 0 || slot >= list.size()) {
            return false;
        }
        CompoundTag entry = list.getCompound(slot);
        ModuleType type = get(ResourceLocation.tryParse(entry.getString(KEY_ID)));
        if (type == null || !type.toggleable()) {
            return false;
        }
        boolean was = !entry.contains(KEY_ON) || entry.getBoolean(KEY_ON);
        if (was == on) {
            return false;
        }
        StackData.edit(armor, d -> d.getList(TAG, Tag.TAG_COMPOUND).getCompound(slot).putBoolean(KEY_ON, on));
        return true;
    }

    // 列表空了连键一起删、NBT 空了整个删，免得和没装过的同种物品叠不起来
    @Nullable
    public static ResourceLocation remove(ItemStack armor, int slot) {
        CompoundTag tag = StackData.peekOrNull(armor);
        if (tag == null || !tag.contains(TAG, Tag.TAG_LIST)) {
            return null;
        }
        ListTag list = tag.getList(TAG, Tag.TAG_COMPOUND);
        if (slot < 0 || slot >= list.size()) {
            return null;
        }
        ResourceLocation id = ResourceLocation.tryParse(list.getCompound(slot).getString(KEY_ID));
        StackData.edit(armor, d -> {
            ListTag edited = d.getList(TAG, Tag.TAG_COMPOUND);
            edited.remove(slot);
            if (edited.isEmpty()) {
                d.remove(TAG);
            }
        });
        return id;
    }

    public static boolean hasSlot(ItemStack armor, int slot) {
        return slot >= 0 && slot < count(armor);
    }
}
