package com.flameforge.essentialcraft5.api;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.player.WindWishes;
import com.flameforge.essentialcraft5.registry.ECTags;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

/**
 * 风之好感的系数、加好感和几个物品标签；好感度本身存在 {@link IPlayerData} 里。
 * 加好感一律走 {@link #add}，它顺带给风之触、查风之真名，调用方不要再自己加风之触。
 */
public final class WindAffinity {

    /** 原作 getPlayerWindRevModifier 的起始值 */
    public static final float BASE_COEFFICIENT = 0.1F;
    /** 每次加好感给的风之触时长（原作 1000 tick） */
    public static final int WIND_TOUCH_TICKS = 1000;
    public static final ResourceLocation WIND_TOUCH = EssentialCraft5.id("wind_touch");

    /** 戴着就不受风的捉弄（抗性指环） */
    public static final TagKey<Item> WIND_RESISTANT = ECTags.modItem("wind_resistant");
    /** 风之好感事件改成元素增益（β 指环） */
    public static final TagKey<Item> WIND_BOON = ECTags.modItem("wind_boon");
    /** 好感事件时 15% 给受困之风（捕风挂坠） */
    public static final TagKey<Item> WIND_CATCHER = ECTags.modItem("wind_catcher");

    private WindAffinity() {
    }

    @Nullable
    private static IPlayerData data(Player player) {
        return player.getCapability(ECCapabilities.PLAYER_DATA).orElse(null);
    }

    public static int points(Player player) {
        IPlayerData data = player instanceof FakePlayer ? null : data(player);
        return data == null ? 0 : data.getWindPoints();
    }

    public static boolean isWindbound(Player player) {
        IPlayerData data = player instanceof FakePlayer ? null : data(player);
        return data != null && data.isWindbound();
    }

    public static float coefficient(Player player) {
        // 按 float 一件件加（同原作 retFlt += …），先盔甲后饰品
        float coefficient = baseCoefficient();
        for (ItemStack armor : player.getInventory().armor) {
            coefficient += bonus(armor, player);
        }
        // 饰品走 CuriosCompat 的每玩家缓存（被 general.baubles.disabled 关掉的不算）
        for (ItemStack curio : CuriosCompat.equipped(player)) {
            coefficient += bonus(curio, player);
        }
        return coefficient;
    }

    private static float bonus(ItemStack stack, Player player) {
        return !stack.isEmpty() && stack.getItem() instanceof IWindAffinityItem item ? item.getWindAffinity(stack, player) : 0F;
    }

    public static float baseCoefficient() {
        return Config.baseCoefficient == null ? BASE_COEFFICIENT : (float) ECConfig.get(Config.baseCoefficient);
    }

    public static boolean isWearing(Player player, TagKey<Item> tag) {
        for (ItemStack armor : player.getInventory().armor) {
            if (armor.is(tag)) {
                return true;
            }
        }
        return CuriosCompat.has(player, tag);
    }

    /** 按系数加好感，返回实得多少；只在服务端调，FakePlayer 和客户端调用什么都不做。 */
    public static int add(Player player, int raw) {
        if (player instanceof FakePlayer || player.level().isClientSide) {
            return 0;
        }
        IPlayerData data = data(player);
        if (data == null) {
            return 0;
        }
        int gained = scaled(raw, coefficient(player));
        data.setWindPoints((int) Math.max(0L, Math.min(Integer.MAX_VALUE, (long) data.getWindPoints() + gained)));
        MobEffect touch = ForgeRegistries.MOB_EFFECTS.getValue(WIND_TOUCH);
        if (touch != null) {
            // 环境效果、显示粒子，同原作
            player.addEffect(new MobEffectInstance(touch, WIND_TOUCH_TICKS, 0, true, true));
        }
        // 好感涨了可能让风之真名第一次成立（还要心愿够数），成立时发手册进度
        WindWishes.checkTrueName(player);
        return gained;
    }

    /** 原作的取整：{@code amount *= modifier}（int × float 按 float 算完截断），负数按 0 */
    public static int scaled(int raw, float coefficient) {
        int gained = (int) (raw * coefficient);
        return Math.max(0, gained);
    }

    public static final class Config {
        public static ForgeConfigSpec.DoubleValue baseCoefficient;

        private Config() {
        }

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.comment("Wind relations (the wind's favour towards a player).", "风之好感").push("wind_affinity");
            baseCoefficient = builder.comment("Base multiplier for wind relation gains, before armor and baubles.",
                            "风之好感收益的基础系数（再加上盔甲、饰品的加成）")
                    .defineInRange("base_coefficient", 0.1D, 0D, 100D);
            builder.pop();
        }
    }

    /**
     * 风暴术士掉的受困之风带这个标记：照样能当合成材料，但打碎时不给好感。
     * 雷雨刷怪不该变相压低风之眷顾的门槛。
     */
    public static final String STORM_RESIDUE_KEY = "StormResidue";

    public static boolean isStormResidue(ItemStack stack) {
        return !stack.isEmpty() && stack.getTag() != null && stack.getTag().getBoolean(STORM_RESIDUE_KEY);
    }

    /** 打上风暴余息标记（掉落表用 set_nbt 打，这里给测试、展示厅） */
    public static ItemStack markStormResidue(ItemStack stack) {
        if (!stack.isEmpty()) {
            stack.getOrCreateTag().putBoolean(STORM_RESIDUE_KEY, true);
        }
        return stack;
    }
}
