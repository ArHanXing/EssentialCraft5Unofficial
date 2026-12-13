package com.flameforge.essentialcraft5.lore;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECHoannaPortal;
import com.flameforge.essentialcraft5.registry.ECScrolls;
import net.minecraft.advancements.Advancement;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

import java.util.function.IntPredicate;

// 读过哪一卷记在代码发的隐藏进度里：进度按玩家存盘、原版自动同步给本人，手册按它锁条目、打勾，不用另加玩家数据和网络包。
// 集齐发过就不收回，之后把门打开也不撤。
// 「掉给过哪几卷」按位存在 PERSISTED_NBT_TAG 里，死亡重生、从末地回来由 Forge 复制过去。
public final class ScrollVolumes {

    public static final int COUNT = 7;
    // 门关着时只算主世界拿得到的：序 + 卷一～卷四
    public static final int OVERWORLD = 5;
    public static final String TAG = "Volume";
    /** 进度 JSON 里唯一的条件名（minecraft:impossible，只由代码发） */
    public static final String CRITERION = "awarded_by_code";
    public static final ResourceLocation COMPLETE = EssentialCraft5.id("guide/scrolls/complete");
    /** PERSISTED_NBT_TAG 里记「掉给过哪几卷」的键（int，按位） */
    public static final String TAG_GIVEN = EssentialCraft5.MODID + ":scrolls_given";

    private static final String LABEL_KEY = "lore.essentialcraft5.scroll.v%d.label";
    private static final String TITLE_KEY = "lore.essentialcraft5.scroll.v%d.title";
    public static final String MSG_COMPLETE_ALL = "message.essentialcraft5.ancient_scroll.complete_all";
    public static final String MSG_COMPLETE_OVERWORLD = "message.essentialcraft5.ancient_scroll.complete_overworld";
    /**
     * 同上两句的「不提手册」版：general.ancient_scrolls.enabled 关掉时「古卷」整章藏掉，手里剩下的残卷照样能读、照样能集齐，
     * 这时再说「手册里最后一篇打上了勾」就是假话
     */
    public static final String MSG_COMPLETE_ALL_PLAIN = "message.essentialcraft5.ancient_scroll.complete_all_plain";
    public static final String MSG_COMPLETE_OVERWORLD_PLAIN = "message.essentialcraft5.ancient_scroll.complete_overworld_plain";

    private static final ResourceLocation[] ADVANCEMENTS = new ResourceLocation[COUNT];

    static {
        ADVANCEMENTS[0] = EssentialCraft5.id("guide/scrolls/preface");
        for (int v = 1; v < COUNT; v++) {
            ADVANCEMENTS[v] = EssentialCraft5.id("guide/scrolls/book_" + v);
        }
    }

    private ScrollVolumes() {
    }

    public static boolean valid(int volume) {
        return volume >= 0 && volume < COUNT;
    }

    public static ResourceLocation advancement(int volume) {
        if (!valid(volume)) {
            throw new IllegalArgumentException("没有这一卷：" + volume);
        }
        return ADVANCEMENTS[volume];
    }

    public static String labelKey(int volume) {
        return String.format(LABEL_KEY, volume);
    }

    public static String titleKey(int volume) {
        return String.format(TITLE_KEY, volume);
    }

    public static Component label(int volume) {
        return Component.translatable(labelKey(volume));
    }

    public static int requiredCount(boolean portalEnabled) {
        return portalEnabled ? COUNT : OVERWORLD;
    }

    public static boolean isSetComplete(IntPredicate read, boolean portalEnabled) {
        int need = requiredCount(portalEnabled);
        for (int v = 0; v < need; v++) {
            if (!read.test(v)) {
                return false;
            }
        }
        return true;
    }

    public static boolean isRead(ServerPlayer player, int volume) {
        return valid(volume) && done(player, ADVANCEMENTS[volume]);
    }

    public static boolean isGiven(ServerPlayer player, int volume) {
        return valid(volume) && (givenBits(player) & (1 << volume)) != 0;
    }

    public static boolean has(ServerPlayer player, int volume) {
        return isRead(player, volume) || isGiven(player, volume);
    }

    public static void markGiven(ServerPlayer player, int volume) {
        if (!valid(volume)) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        // getCompound 在没有这个子标签时返回一个新的空标签，没挂在 data 上，改完要 put 回去
        CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        persisted.putInt(TAG_GIVEN, persisted.getInt(TAG_GIVEN) | (1 << volume));
        data.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private static int givenBits(ServerPlayer player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getInt(TAG_GIVEN);
    }

    public static boolean complete(ServerPlayer player) {
        return done(player, COMPLETE);
    }

    public static boolean award(ServerPlayer player, int volume) {
        if (!valid(volume) || isRead(player, volume)) {
            return false;
        }
        return award(player, ADVANCEMENTS[volume]);
    }

    public static boolean tryAwardComplete(ServerPlayer player) {
        if (complete(player)) {
            return false;
        }
        boolean portal = ECHoannaPortal.Config.portalEnabled();
        if (!isSetComplete(v -> isRead(player, v), portal) || !award(player, COMPLETE)) {
            return false;
        }
        player.sendSystemMessage(Component.translatable(completeMessageKey(portal, ECScrolls.Config.values().enabled())));
        player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1F, 1F);
        return true;
    }

    public static String completeMessageKey(boolean portalEnabled, boolean chapterShown) {
        if (portalEnabled) {
            return chapterShown ? MSG_COMPLETE_ALL : MSG_COMPLETE_ALL_PLAIN;
        }
        return chapterShown ? MSG_COMPLETE_OVERWORLD : MSG_COMPLETE_OVERWORLD_PLAIN;
    }

    // MRUResistance.vulnerability 把它加进「其它饰品」那一项，那边只在服务端结算时调
    public static float setResistance(ServerPlayer player) {
        double value = ECScrolls.Config.values().setResistance();
        if (value <= 0D || !complete(player)) {
            return 0F;
        }
        return (float) value;
    }

    private static boolean done(ServerPlayer player, ResourceLocation id) {
        Advancement advancement = player.server.getAdvancements().getAdvancement(id);
        return advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    private static boolean award(ServerPlayer player, ResourceLocation id) {
        Advancement advancement = player.server.getAdvancements().getAdvancement(id);
        return advancement != null && player.getAdvancements().award(advancement, CRITERION);
    }
}
