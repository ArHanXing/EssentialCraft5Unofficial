package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.entity.boss.CalamityHeartSummon;
import com.flameforge.essentialcraft5.matrix.MatrixRank;
import com.flameforge.essentialcraft5.registry.ECCalamityHeart;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 打倒以后变空（TAG_SPENT）回到召唤者背包，再召要吃 cores_per_resummon 个暗影核心；没打倒原样退回。
// 新合成的没有这个标签，算满的，召唤不另扣。
public class CalamityBeaconItem extends Item {

    public static final String TAG_SPENT = "spent";

    public CalamityBeaconItem(Properties properties) {
        super(properties);
    }

    public static boolean isSpent(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.getBoolean(TAG_SPENT);
    }

    public static void setSpent(ItemStack stack, boolean spent) {
        if (spent) {
            stack.getOrCreateTag().putBoolean(TAG_SPENT, true);
        } else if (stack.getTag() != null) {
            stack.getTag().remove(TAG_SPENT);
            if (stack.getTag().isEmpty()) {
                stack.setTag(null);
            }
        }
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(level instanceof ServerLevel server) || !(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.PASS;
        }
        CalamityHeartSummon.Outcome outcome = CalamityHeartSummon.summon(player, server, context.getClickedPos(), stack);
        if (outcome.result() != CalamityHeartSummon.Result.NOT_REAL_PLAYER) {
            player.displayClientMessage(outcome.message(player), !outcome.ok());
        }
        return outcome.ok() ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return !isSpent(stack);
    }

    public static MutableComponent needLine(boolean needCalamity, int gate) {
        String key = "tooltip.essentialcraft5.calamity_beacon." + (needCalamity ? "need" : "need_any");
        return gate > 0 ? Component.translatable(key, MatrixRank.rankName(gate)) : Component.translatable(key + "_unranked");
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        ECCalamityHeart.Config.Summon summon = ECCalamityHeart.Config.values().summon();
        tooltip.add(Component.translatable("tooltip.essentialcraft5.calamity_beacon.usage").withStyle(ChatFormatting.GRAY));
        boolean needCalamity = CalamityHeartSummon.requiresCalamity(summon);
        tooltip.add(needLine(needCalamity, MatrixRank.enabled() ? MatrixRank.Gate.CALAMITY_BEACON.required() : 0).withStyle(ChatFormatting.GRAY));
        int extra = needCalamity ? 0 : summon.coresExtraWithoutCalamity();
        if (isSpent(stack)) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.calamity_beacon.spent", summon.coresPerResummon() + extra)
                    .withStyle(ChatFormatting.GOLD));
        } else if (extra > 0) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.calamity_beacon.full_extra", extra).withStyle(ChatFormatting.LIGHT_PURPLE));
        } else {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.calamity_beacon.full").withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        tooltip.add(Component.translatable("tooltip.essentialcraft5.calamity_beacon.refund").withStyle(ChatFormatting.DARK_GRAY));
    }
}
