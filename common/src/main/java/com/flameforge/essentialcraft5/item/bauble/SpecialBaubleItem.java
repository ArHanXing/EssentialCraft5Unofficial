package com.flameforge.essentialcraft5.item.bauble;

import com.flameforge.essentialcraft5.api.IUBMRUGainModifyHandler;
import com.flameforge.essentialcraft5.api.IWindAffinityItem;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

// 同种只生效一件：canEquip 拒第二件；物品自己的钩子不走 CuriosCompat 的生效判断，要再用 isActive 确认，用指令塞进两件也只算一件。
// 说明文字沿用原作的 |a |c 颜色码和 |n 换行，显示时转成格式码。
public class SpecialBaubleItem extends Item implements ICurioItem, IUBMRUGainModifyHandler, IWindAffinityItem {

    @FunctionalInterface
    public interface GainModifier {
        float modify(float original, ItemStack stack, RandomSource random, Player player);
    }

    @FunctionalInterface
    public interface WornTick {
        void tick(Player player, ItemStack stack);
    }

    public static final class Settings {
        @Nullable
        GainModifier gain;
        float windAffinity;
        @Nullable
        WornTick tick;
        boolean detail;
        @Nullable
        Supplier<Object[]> args;

        private Settings() {
        }

        public static Settings of() {
            return new Settings();
        }

        public Settings gain(GainModifier gain) {
            this.gain = gain;
            return this;
        }

        public Settings windAffinity(float windAffinity) {
            this.windAffinity = windAffinity;
            return this;
        }

        public Settings tick(WornTick tick) {
            this.tick = tick;
            return this;
        }

        public Settings detail() {
            this.detail = true;
            return this;
        }

        // 串里要写百分号时写 %%。客户端读的是进服时同步来的服务端配置，热重载由 S2CConfigResyncPacket 重发
        public Settings args(Supplier<Object[]> args) {
            this.args = args;
            return this;
        }
    }

    private static final Object[] NO_ARGS = new Object[0];

    private final String slot;
    private final Settings settings;

    // 真正决定能进哪个槽的是物品标签（ECBaubles 注册时加的 curios:*），slot 只是记下来给测试、手册用
    public SpecialBaubleItem(Properties properties, String slot, Settings settings) {
        super(properties);
        this.slot = slot;
        this.settings = settings;
    }

    public String slot() {
        return slot;
    }

    // 不经过 CuriosCompat 查询的钩子（UBMRU 修正、curioTick、风之好感）靠这个保证同种只生效一件
    public static boolean isActive(LivingEntity wearer, ItemStack stack) {
        return !stack.isEmpty() && !CuriosCompat.isDisabled(stack) && CuriosCompat.find(wearer, stack.getItem()) == stack;
    }

    public static boolean isWearer(@Nullable LivingEntity entity) {
        return entity instanceof Player && !(entity instanceof FakePlayer);
    }

    @Override
    public boolean canEquip(SlotContext slotContext, ItemStack stack) {
        return CuriosCompat.onlyOneEquipped(slotContext, stack);
    }

    @Override
    public boolean canEquipFromUse(SlotContext slotContext, ItemStack stack) {
        return true;
    }

    @Override
    public void curioTick(SlotContext slotContext, ItemStack stack) {
        WornTick tick = settings.tick;
        LivingEntity entity = slotContext.entity();
        if (tick == null || slotContext.cosmetic() || entity == null || entity.level().isClientSide || !isWearer(entity)) {
            return;
        }
        if (isActive(entity, stack)) {
            tick.tick((Player) entity, stack);
        }
    }

    @Override
    public float getModifiedValue(float original, ItemStack stack, RandomSource random, Player player) {
        GainModifier gain = settings.gain;
        if (gain == null || !isActive(player, stack)) {
            return original;
        }
        return gain.modify(original, stack, random, player);
    }

    @Override
    public float getWindAffinity(ItemStack stack, Player player) {
        return settings.windAffinity != 0F && isActive(player, stack) ? settings.windAffinity : 0F;
    }

    public String helpKey() {
        var id = ForgeRegistries.ITEMS.getKey(this);
        return "tooltip.essentialcraft5.bauble." + (id == null ? "unknown" : id.getPath());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        appendExtraLines(stack, tooltip);
        String key = helpKey();
        Object[] args = settings.args == null ? NO_ARGS : settings.args.get();
        tooltip.addAll(legacyLines(Component.translatable(key, args).getString(), ChatFormatting.GRAY));
        if (settings.detail) {
            tooltip.addAll(legacyLines(Component.translatable(key + ".detail", args).getString(), ChatFormatting.DARK_GRAY));
        }
        tooltip.add(CuriosCompat.onlyOneTooltip());
        if (CuriosCompat.isDisabled(stack)) {
            tooltip.add(CuriosCompat.disabledTooltip());
        }
    }

    protected void appendExtraLines(ItemStack stack, List<Component> tooltip) {
    }

    public static List<Component> legacyLines(String text, ChatFormatting base) {
        List<Component> lines = new ArrayList<>();
        for (String raw : text.split("\\|n", -1)) {
            StringBuilder line = new StringBuilder();
            for (int i = 0; i < raw.length(); i++) {
                char c = raw.charAt(i);
                if (c == '|' && i + 1 < raw.length() && ChatFormatting.getByCode(raw.charAt(i + 1)) != null) {
                    line.append('\u00a7').append(raw.charAt(i + 1));
                    i++;
                } else {
                    line.append(c);
                }
            }
            if (!line.isEmpty()) {
                lines.add(Component.literal(line.toString()).withStyle(base));
            }
        }
        return lines;
    }
}
