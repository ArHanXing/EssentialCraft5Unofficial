package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.registry.ECWindGear;
import com.flameforge.essentialcraft5.util.ECLevels;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

// 开挖时两端按同一套规则各换一次，客户端预测的挖掘进度才和服务端一致（原作只在服务端换，进度会跳）；左键被领地取消也照换，服务端没换成的发格子包改回。
// 按挖掘速度选形态，结果同原作按 harvestTool 选；附魔、铁砧累计惩罚按形态分开存，耐久和名字共用一份（原作每个形态各一份耐久，一把用坏五把全没）。
// 非锄形态靠 extraAction 声明能 HOE_TILL，Forge 的 getToolModifiedState 才放行锄地；放置捕获被领地拒绝时整格还原、耐久也退。
// LeftClickBlock 在服务端先于原版的距离检查、坐标是客户端填的：先查够不够得着、区块是否完整加载再读方块，不然能让主线程同步等远处区块加载。
public final class WindToolForms {

    public static final String FORMS_KEY = "essentialcraft5_wind_forms";
    public static final List<String> PER_FORM_KEYS = List.of(ItemStack.TAG_ENCH, "RepairCost");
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
        float bestSpeed = current.item().getDestroySpeed(stack, state);
        boolean bestCorrect = current.item().isCorrectToolForDrops(stack, state);
        for (Form form : Form.values()) {
            if (form == current) {
                continue;
            }
            Item item = form.item();
            float speed = item.getDestroySpeed(stack, state);
            boolean correct = item.isCorrectToolForDrops(stack, state);
            if (speed > bestSpeed || (speed == bestSpeed && correct && !bestCorrect)) {
                best = form;
                bestSpeed = speed;
                bestCorrect = correct;
            }
        }
        return best == current ? null : best;
    }

    public static ItemStack transform(ItemStack stack, Form target) {
        Form from = Form.of(stack);
        if (from == null || from == target) {
            return stack;
        }
        ResourceLocation targetId = ForgeRegistries.ITEMS.getKey(target.item());
        if (targetId == null) {
            return stack;
        }
        CompoundTag root = stack.save(new CompoundTag());   // save 里的 tag 已经是副本
        root.putString("id", targetId.toString());
        CompoundTag tag = root.getCompound("tag");
        CompoundTag forms = tag.getCompound(FORMS_KEY);

        CompoundTag own = new CompoundTag();
        for (String key : PER_FORM_KEYS) {
            Tag value = tag.get(key);
            if (value != null) {
                own.put(key, value);
                tag.remove(key);
            }
        }
        if (own.isEmpty()) {
            forms.remove(from.key());
        } else {
            forms.put(from.key(), own);
        }

        CompoundTag restored = forms.getCompound(target.key());
        forms.remove(target.key());
        for (String key : PER_FORM_KEYS) {
            Tag value = restored.get(key);
            if (value != null) {
                tag.put(key, value);
            }
        }

        if (forms.isEmpty()) {
            tag.remove(FORMS_KEY);
        } else {
            tag.put(FORMS_KEY, forms);
        }
        if (tag.isEmpty()) {
            root.remove("tag");
        } else {
            root.put("tag", tag);
        }
        ItemStack next = ItemStack.of(root);
        return next.isEmpty() ? stack : next;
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
        if (!player.canReach(pos, REACH_PADDING) || !ECLevels.isFullyLoaded(level, pos)) {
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
        replaceMainHand(player, transform(held, target));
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
        replaceMainHand(player, transform(stack, Form.SWORD));
    }

    // 同一格前后都是风之工具时不做换手动画：原作用原版动画，挖第一下时手会往下沉一次
    public static boolean isMorph(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return !slotChanged && Form.of(oldStack) != null && Form.of(newStack) != null;
    }

    /** 非锄形态额外声明能做的动作：锄地（原作任何形态右键都是锄地） */
    public static boolean extraAction(ToolAction action) {
        return action == ToolActions.HOE_TILL;
    }

    public static InteractionResult useOn(UseOnContext context, Function<UseOnContext, InteractionResult> own) {
        InteractionResult tilled = Form.HOE.item().useOn(context);
        return tilled != InteractionResult.PASS ? tilled : own.apply(context);
    }

    public static Map<Enchantment, Integer> storedEnchantments(ItemStack stack, Form form) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(FORMS_KEY, Tag.TAG_COMPOUND)) {
            return Map.of();
        }
        ListTag list = tag.getCompound(FORMS_KEY).getCompound(form.key()).getList(ItemStack.TAG_ENCH, Tag.TAG_COMPOUND);
        return list.isEmpty() ? Map.of() : EnchantmentHelper.deserializeEnchantments(list);
    }

    public static int storedRepairCost(ItemStack stack, Form form) {
        CompoundTag tag = stack.getTag();
        if (tag == null) {
            return 0;
        }
        return tag.getCompound(FORMS_KEY).getCompound(form.key()).getInt("RepairCost");
    }

    public static void appendTooltip(ItemStack stack, List<Component> tooltip) {
        Form form = Form.of(stack);
        if (form == null) {
            return;
        }
        tooltip.add(Component.translatable("tooltip.essentialcraft5.wind_tool.form", Component.translatable(form.nameKey()))
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.essentialcraft5.wind_tool.hint").withStyle(ChatFormatting.GRAY));
        Map<Form, Map<Enchantment, Integer>> stored = new LinkedHashMap<>();
        for (Form other : Form.values()) {
            if (other != form) {
                Map<Enchantment, Integer> enchantments = storedEnchantments(stack, other);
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
            for (Map.Entry<Enchantment, Integer> entry : enchantments.entrySet()) {
                if (!first) {
                    names.append(Component.translatable("tooltip.essentialcraft5.wind_tool.separator").withStyle(ChatFormatting.DARK_GRAY));
                }
                names.append(entry.getKey().getFullname(entry.getValue()));
                first = false;
            }
            tooltip.add(Component.translatable("tooltip.essentialcraft5.wind_tool.stored_form", Component.translatable(other.nameKey()), names)
                    .withStyle(ChatFormatting.DARK_AQUA));
        });
    }
}
