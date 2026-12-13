package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.client.ScrollsClient;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.lore.ScrollVolumes;
import com.flameforge.essentialcraft5.registry.ECScrolls;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.neoforged.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// 有没有卷号用 contains 判断，0（序）是有效值；没有或越界（指令给出来的）就是无字残卷，不能读。
// 读过的卷客户端按自己收到的进度不起手，服务端在起手和读完时各再判一次兜底。
public class AncientScrollItem extends Item implements CreativeVariants {

    private static final int[] SEAL_COLORS = {0x8B5A2B, 0x8E5CC9, 0x6FC7C2, 0x5FBF3F, 0xD9822B, 0xA8A29A, 0xB0263A};
    private static final int BLANK_SEAL = 0x5A5A5A;
    private static final int PAGE_SOUND_INTERVAL = 10;

    public static final String NAME_VOLUME = "item.essentialcraft5.ancient_scroll.volume";
    public static final String NAME_BLANK = "item.essentialcraft5.ancient_scroll.blank";
    public static final String TOOLTIP_READ = "tooltip.essentialcraft5.ancient_scroll.read";
    public static final String TOOLTIP_UNREAD = "tooltip.essentialcraft5.ancient_scroll.unread";
    public static final String TOOLTIP_HOLD = "tooltip.essentialcraft5.ancient_scroll.hold_to_read";
    public static final String TOOLTIP_BLANK = "tooltip.essentialcraft5.ancient_scroll.blank";
    public static final String MSG_FINISHED = "message.essentialcraft5.ancient_scroll.finished";
    // 古卷章关掉（general.ancient_scrolls.enabled）时整章藏掉，不能再说「手册里多了一篇」
    public static final String MSG_FINISHED_PLAIN = "message.essentialcraft5.ancient_scroll.finished_plain";
    public static final String MSG_ALREADY_READ = "message.essentialcraft5.ancient_scroll.already_read";
    public static final String MSG_BLANK = "message.essentialcraft5.ancient_scroll.blank";

    public AncientScrollItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(int volume, int count) {
        ItemStack stack = new ItemStack(ECScrolls.ANCIENT_SCROLL.get(), count);
        if (ScrollVolumes.valid(volume)) {
            StackData.edit(stack, d -> d.putInt(ScrollVolumes.TAG, volume));
        }
        return stack;
    }

    public static int volume(ItemStack stack) {
        if (!(stack.getItem() instanceof AncientScrollItem)) {
            return -1;
        }
        CompoundTag tag = StackData.peekOrNull(stack);
        if (tag == null || !tag.contains(ScrollVolumes.TAG, Tag.TAG_ANY_NUMERIC)) {
            return -1;
        }
        int volume = tag.getInt(ScrollVolumes.TAG);
        return ScrollVolumes.valid(volume) ? volume : -1;
    }

    public static int tint(ItemStack stack, int layer) {
        if (layer != 1) {
            return -1;
        }
        int volume = volume(stack);
        return volume < 0 ? BLANK_SEAL : SEAL_COLORS[volume];
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        int volume = volume(stack);
        if (volume < 0) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable(MSG_BLANK), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (alreadyRead(level, player, volume)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable(MSG_ALREADY_READ), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    private static boolean alreadyRead(Level level, Player player, int volume) {
        if (level.isClientSide) {
            return FMLEnvironment.dist.isClient() && ScrollsClient.isRead(volume);
        }
        return player instanceof ServerPlayer server && ScrollVolumes.isRead(server, volume);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return ECScrolls.Config.values().readTicks();
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    // 别人的客户端也会走这里，要判断是不是本地玩家
    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (!level.isClientSide || !(entity instanceof Player player) || !player.isLocalPlayer()) {
            return;
        }
        if ((getUseDuration(stack, entity) - remaining) % PAGE_SOUND_INTERVAL == 0) {
            level.playLocalSound(entity.getX(), entity.getY(), entity.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS,
                    1F, 0.9F + level.random.nextFloat() * 0.2F, false);
        }
    }

    // 起手以后才在别处读完同一卷的，不消耗、不重发
    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!(entity instanceof ServerPlayer player)) {
            return stack;
        }
        int volume = volume(stack);
        if (volume < 0) {
            return stack;
        }
        if (!ScrollVolumes.award(player, volume)) {
            player.displayClientMessage(Component.translatable(MSG_ALREADY_READ), true);
            return stack;
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        if (ECScrolls.Config.values().consumeOnRead() && !player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        player.displayClientMessage(Component.translatable(finishedMessageKey(ECScrolls.Config.values().enabled()), ScrollVolumes.label(volume)), true);
        ScrollVolumes.tryAwardComplete(player);
        return stack;
    }

    public static String finishedMessageKey(boolean chapterShown) {
        return chapterShown ? MSG_FINISHED : MSG_FINISHED_PLAIN;
    }

    @Override
    public Component getName(ItemStack stack) {
        int volume = volume(stack);
        return volume < 0 ? Component.translatable(NAME_BLANK) : Component.translatable(NAME_VOLUME, ScrollVolumes.label(volume));
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int volume = volume(stack);
        if (volume < 0) {
            tooltip.add(Component.translatable(TOOLTIP_BLANK).withStyle(ChatFormatting.GRAY));
            return;
        }
        tooltip.add(Component.translatable(ScrollVolumes.titleKey(volume)).withStyle(ChatFormatting.LIGHT_PURPLE));
        // 已读 / 未读只有客户端知道（按本人收到的进度）；服务端拼提示（极少见）时不写这两行
        Boolean read = FMLEnvironment.dist.isClient() ? ScrollsClient.isRead(volume) : null;
        if (read == null) {
            return;
        }
        if (read) {
            tooltip.add(Component.translatable(TOOLTIP_READ).withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable(TOOLTIP_UNREAD).withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.translatable(TOOLTIP_HOLD).withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    @Override
    public List<ItemStack> creativeVariants() {
        List<ItemStack> out = new ArrayList<>(ScrollVolumes.COUNT);
        for (int v = 0; v < ScrollVolumes.COUNT; v++) {
            out.add(of(v, 1));
        }
        return out;
    }
}
