package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.data.LegacyItems;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.registry.ECWindGear;
import com.flameforge.essentialcraft5.util.ECLevels;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;

// 开挖时两端按同一套规则各换一次，客户端预测的挖掘进度才和服务端一致（原作只在服务端换，进度会跳）；左键被领地取消也照换，服务端没换成的发格子包改回。
// 按挖掘速度选形态，结果同原作按 harvestTool 选；附魔、铁砧累计惩罚按形态分开存，耐久和名字共用一份（原作每个形态各一份耐久，一把用坏五把全没）。
// 非锄形态靠 extraAction 声明能 HOE_TILL，getToolModifiedState 才放行锄地；放置捕获被拒时整格还原，耐久由 onPlaceResolved 自己退。
// LeftClickBlock 在服务端先于原版的距离检查、坐标是客户端填的：先查够不够得着、区块是否完整加载再读方块，不然能让主线程同步等远处区块加载。
public final class WindToolForms {

    public static final String FORMS_KEY = "essentialcraft5_wind_forms";
    // 按组件的存档格式存、键就是组件 id；已经写进存档，别改
    public static final List<String> PER_FORM_KEYS = List.of("minecraft:enchantments", "minecraft:repair_cost");
    private static final String ENCHANTMENTS_KEY = "minecraft:enchantments";
    private static final String REPAIR_COST_KEY = "minecraft:repair_cost";
    // 同原版 ServerPlayerGameMode.handleBlockBreakAction：方块触及距离 + 1.5
    public static final double REACH_PADDING = 1.5D;

    private WindToolForms() {
    }

    // 顺序就是挖掘速度相同时的优先顺序
    public enum Form {
        PICKAXE("pickaxe", () -> ECWindGear.WIND_ELEMENTAL_PICKAXE.get()),
        AXE("axe", () -> ECWindGear.WIND_ELEMENTAL_AXE.get()),
        SHOVEL("shovel", () -> ECWindGear.WIND_ELEMENTAL_SHOVEL.get()),
        HOE("hoe", () -> ECWindGear.WIND_ELEMENTAL_HOE.get()),
        SWORD("sword", () -> ECWindGear.WIND_ELEMENTAL_SWORD.get());

        private final String key;
        private final Supplier<? extends Item> item;

        Form(String key, Supplier<? extends Item> item) {
            this.key = key;
            this.item = item;
        }

        /** NBT 里的键，也是翻译键的后缀 */
        public String key() {
            return key;
        }

        public Item item() {
            return item.get();
        }

        public String nameKey() {
            return "tooltip.essentialcraft5.wind_tool.form." + key;
        }

        @Nullable
        public static Form of(ItemStack stack) {
            return !stack.isEmpty() && stack.getItem() instanceof FormItem formItem ? formItem.windForm() : null;
        }
    }

    public interface FormItem {
        Form windForm();
    }

    // 纯函数，两端算出来要一致
    @Nullable
    public static Form bestFormFor(ItemStack stack, BlockState state, BlockGetter level, BlockPos pos) {
        Form current = Form.of(stack);
        if (current == null || state.isAir() || state.getDestroySpeed(level, pos) <= 0F) {
            return null;
        }
        Form best = current;
        float bestSpeed = speed(current.item(), state);
        boolean bestCorrect = correct(current.item(), state);
        for (Form form : Form.values()) {
            if (form == current) {
                continue;
            }
            Item item = form.item();
            float speed = speed(item, state);
            boolean correct = correct(item, state);
            if (speed > bestSpeed || (speed == bestSpeed && correct && !bestCorrect)) {
                best = form;
                bestSpeed = speed;
                bestCorrect = correct;
            }
        }
        return best == current ? null : best;
    }

    // 1.21 的 Item#getDestroySpeed 读的是传进去那个物品栈上的工具组件，拿手里这把去问别的形态只会得到它自己的速度，所以按各形态默认的工具组件算
    private static float speed(Item item, BlockState state) {
        Tool tool = item.components().get(DataComponents.TOOL);
        return tool == null ? 1F : tool.getMiningSpeed(state);
    }

    private static boolean correct(Item item, BlockState state) {
        Tool tool = item.components().get(DataComponents.TOOL);
        return tool != null && tool.isCorrectForDrops(state);
    }

    public static ItemStack transform(ItemStack stack, Form target, @Nullable HolderLookup.Provider registries) {
        Form from = Form.of(stack);
        if (from == null || from == target) {
            return stack;
        }
        if (registries == null) {
            registries = fallbackRegistries();
            if (registries == null) {
                return stack;
            }
        }
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        CompoundTag forms = StackData.peek(stack, FORMS_KEY).copy();

        CompoundTag own = new CompoundTag();
        ItemEnchantments enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (!enchantments.isEmpty()) {
            ItemEnchantments.CODEC.encodeStart(ops, enchantments).result().ifPresent(t -> own.put(ENCHANTMENTS_KEY, t));
        }
        int repairCost = stack.getOrDefault(DataComponents.REPAIR_COST, 0);
        if (repairCost != 0) {
            own.putInt(REPAIR_COST_KEY, repairCost);
        }
        if (own.isEmpty()) {
            forms.remove(from.key());
        } else {
            forms.put(from.key(), own);
        }

        CompoundTag restored = storedForm(forms, target);
        forms.remove(target.key());

        ItemStack next = stack.transmuteCopy(target.item(), stack.getCount());
        if (next.isEmpty()) {
            return stack;
        }
        next.set(DataComponents.ENCHANTMENTS, restored.contains(ENCHANTMENTS_KEY)
                ? ItemEnchantments.CODEC.parse(ops, restored.get(ENCHANTMENTS_KEY)).result().orElse(ItemEnchantments.EMPTY)
                : ItemEnchantments.EMPTY);
        next.set(DataComponents.REPAIR_COST, restored.getInt(REPAIR_COST_KEY));
        if (forms.isEmpty()) {
            StackData.remove(next, FORMS_KEY);
        } else {
            StackData.edit(next, d -> d.put(FORMS_KEY, forms));
        }
        return next;
    }

    /** 收起来的某个形态，1.20.1 存的 {Enchantments, RepairCost} 先换成组件格式 */
    private static CompoundTag storedForm(CompoundTag forms, Form form) {
        CompoundTag stored = forms.getCompound(form.key());
        if (stored.contains("Enchantments") || stored.contains("RepairCost")) {
            return LegacyItems.legacyVanillaKeys(stored);
        }
        return stored;
    }

    @Nullable
    private static HolderLookup.Provider fallbackRegistries() {
        HolderLookup.RegistryLookup<Enchantment> lookup = CommonHooks.resolveLookup(Registries.ENCHANTMENT);
        return lookup == null ? null : HolderLookup.Provider.create(Stream.of(lookup));
    }

    private static void replaceMainHand(Player player, ItemStack next) {
        player.getInventory().setItem(player.getInventory().selected, next);
    }

    // level.isLoaded 只看区块票据，区块还在读盘、生成时就是 true，这时读方块会让主线程同步等它加载完，所以先查 isFullyLoaded。
    // 够不着、没加载完时不知道客户端有没有预测着换，一律发格子包纠正；被取消也照换，只在服务端不换的话客户端每个往返闪一次。
    public static boolean onStartMining(Player player, Level level, BlockPos pos) {
        if (player.isSpectator() || player.isCreative()) {
            return false;
        }
        ItemStack held = player.getMainHandItem();
        if (Form.of(held) == null) {
            return false;
        }
        if (!player.canInteractWithBlock(pos, REACH_PADDING) || !ECLevels.isFullyLoaded(level, pos)) {
            // 不读方块：客户端那边可能已经按同样的规则换了，服务端没换，就把服务端手里的东西发回去
            if (player instanceof ServerPlayer serverPlayer) {
                resync(serverPlayer);
            }
            return false;
        }
        Form target = bestFormFor(held, level.getBlockState(pos), level, pos);
        if (target == null) {
            return false;
        }
        replaceMainHand(player, transform(held, target, level.registryAccess()));
        return true;
    }

    // 容器号 -2 是直接写玩家物品栏的第 n 格
    static void resync(ServerPlayer player) {
        if (player instanceof FakePlayer || player.connection == null) {
            return;
        }
        int slot = player.getInventory().selected;
        player.connection.send(new ClientboundContainerSetSlotPacket(-2, 0, slot, player.getInventory().getItem(slot).copy()));
    }

    public static void afterHit(ItemStack stack, LivingEntity attacker) {
        if (attacker.level().isClientSide || !(attacker instanceof Player player) || player.isSpectator()) {
            return;
        }
        if (stack.isEmpty() || player.getMainHandItem() != stack) {
            return;
        }
        Form form = Form.of(stack);
        if (form == null || form == Form.SWORD) {
            return;
        }
        replaceMainHand(player, transform(stack, Form.SWORD, player.level().registryAccess()));
    }

    // 同一格前后都是风之工具时不做换手动画：原作用原版动画，挖第一下时手会往下沉一次
    public static boolean isMorph(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return !slotChanged && Form.of(oldStack) != null && Form.of(newStack) != null;
    }

    /** 非锄形态额外声明能做的动作：锄地（原作任何形态右键都是锄地） */
    public static boolean extraAction(ItemAbility action) {
        return action == ItemAbilities.HOE_TILL;
    }

    public static InteractionResult useOn(UseOnContext context, Function<UseOnContext, InteractionResult> own) {
        ItemStack stack = context.getItemInHand();
        int damageBefore = stack.getDamageValue();
        PENDING_REFUND.remove();
        InteractionResult tilled = Form.HOE.item().useOn(context);
        InteractionResult result = tilled != InteractionResult.PASS ? tilled : own.apply(context);
        if (result.consumesAction() && context.getPlayer() != null && context.getLevel().captureBlockSnapshots
                && stack.getDamageValue() != damageBefore) {
            PENDING_REFUND.set(new PendingRefund(context.getPlayer(), stack, context.getClickedPos(), damageBefore));
        }
        return result;
    }

    public static void onPlaceResolved(BlockEvent.EntityPlaceEvent event) {
        PendingRefund pending = PENDING_REFUND.get();
        if (pending == null) {
            return;
        }
        PENDING_REFUND.remove();
        if (event.isCanceled() && event.getEntity() == pending.player() && event.getPos().equals(pending.pos())) {
            pending.stack().setDamageValue(pending.damageBefore());
        }
    }

    // NeoForge 的放置捕获被拒时要把物品还原，但它存的是物品组件的活引用，耐久其实没退，只能自己记下来退
    private record PendingRefund(Player player, ItemStack stack, BlockPos pos, int damageBefore) {
    }

    private static final ThreadLocal<PendingRefund> PENDING_REFUND = new ThreadLocal<>();

    public static ItemEnchantments storedEnchantments(ItemStack stack, Form form, @Nullable HolderLookup.Provider registries) {
        CompoundTag tag = StackData.peekOrNull(stack);
        if (tag == null || !tag.contains(FORMS_KEY, Tag.TAG_COMPOUND)) {
            return ItemEnchantments.EMPTY;
        }
        CompoundTag stored = storedForm(tag.getCompound(FORMS_KEY), form);
        if (!stored.contains(ENCHANTMENTS_KEY)) {
            return ItemEnchantments.EMPTY;
        }
        if (registries == null) {
            registries = fallbackRegistries();
            if (registries == null) {
                return ItemEnchantments.EMPTY;
            }
        }
        return ItemEnchantments.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), stored.get(ENCHANTMENTS_KEY))
                .result().orElse(ItemEnchantments.EMPTY);
    }

    public static int storedRepairCost(ItemStack stack, Form form) {
        CompoundTag tag = StackData.peekOrNull(stack);
        if (tag == null) {
            return 0;
        }
        return storedForm(tag.getCompound(FORMS_KEY), form).getInt(REPAIR_COST_KEY);
    }

    public static void appendTooltip(ItemStack stack, List<Component> tooltip, @Nullable HolderLookup.Provider registries) {
        Form form = Form.of(stack);
        if (form == null) {
            return;
        }
        tooltip.add(Component.translatable("tooltip.essentialcraft5.wind_tool.form", Component.translatable(form.nameKey()))
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.essentialcraft5.wind_tool.hint").withStyle(ChatFormatting.GRAY));
        Map<Form, ItemEnchantments> stored = new LinkedHashMap<>();
        for (Form other : Form.values()) {
            if (other != form) {
                ItemEnchantments enchantments = storedEnchantments(stack, other, registries);
                if (!enchantments.isEmpty()) {
                    stored.put(other, enchantments);
                }
            }
        }
        if (stored.isEmpty()) {
            return;
        }
        tooltip.add(Component.translatable("tooltip.essentialcraft5.wind_tool.stored").withStyle(ChatFormatting.GRAY));
        stored.forEach((other, enchantments) -> {
            MutableComponent names = Component.empty();
            boolean first = true;
            for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchantments.entrySet()) {
                if (!first) {
                    names.append(Component.translatable("tooltip.essentialcraft5.wind_tool.separator").withStyle(ChatFormatting.DARK_GRAY));
                }
                names.append(Enchantment.getFullname(entry.getKey(), entry.getIntValue()));
                first = false;
            }
            tooltip.add(Component.translatable("tooltip.essentialcraft5.wind_tool.stored_form", Component.translatable(other.nameKey()), names)
                    .withStyle(ChatFormatting.DARK_AQUA));
        });
    }
}
