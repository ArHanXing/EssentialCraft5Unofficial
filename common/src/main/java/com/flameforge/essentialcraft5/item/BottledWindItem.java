package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.api.WindAffinity;
import com.flameforge.essentialcraft5.player.WindRelations;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 只在服务端扣：原作两端都 shrink，客户端先扣、服务端再扣，靠同步盖回来。
// FakePlayer 右键不处理、不扣（原作 FakePlayer 加不了好感，白白打碎）；创造模式照原作也扣。
public class BottledWindItem extends Item {

    public static final String STORM_RESIDUE_TOOLTIP = "tooltip.essentialcraft5.storm_residue";
    public static final String STORM_RESIDUE_REFUSED = "message.essentialcraft5.storm_residue.refused";

    private final int release;

    public BottledWindItem(Properties properties, int release) {
        super(properties);
        this.release = release;
    }

    public int release() {
        return release;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof FakePlayer) {
            return InteractionResultHolder.pass(stack);
        }
        if (WindAffinity.isStormResidue(stack)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable(STORM_RESIDUE_REFUSED).withStyle(ChatFormatting.GRAY), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1F, 1F);
            WindRelations.grant(player, release, player.getRandom());
            player.sendSystemMessage(Component.translatable("message.essentialcraft5.wind_keeper.thanks")
                    .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC));
            player.awardStat(Stats.ITEM_USED.get(this));
            stack.shrink(1);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        // 实得按基础系数算（装备、饰品的加成只在服务端算得准）
        if (WindAffinity.isStormResidue(stack)) {
            tooltip.add(Component.translatable(STORM_RESIDUE_TOOLTIP).withStyle(ChatFormatting.DARK_PURPLE));
            return;
        }
        tooltip.add(Component.translatable("tooltip.essentialcraft5.bottled_wind", release, WindAffinity.scaled(release, WindAffinity.baseCoefficient()))
                .withStyle(ChatFormatting.GRAY));
    }
}
