package com.flameforge.essentialcraft5.matrix;

import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.blockentity.MatrixCrucibleBlockEntity;
import com.flameforge.essentialcraft5.blockentity.PlayerPentacleBlockEntity;
import com.flameforge.essentialcraft5.item.SoulStoneItem;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// 开始按钮、界面打勾、GameTest 共用 evaluate，界面上的「全打勾」和服务端真开始是同一套判断。只在服务端用。
// 站点只认自己的或自己能动的五芒星，不拿别人机器里的能量，同 CorruptionGate 记档位的口径；问不出结论时当作还不知道，下一秒再问。
// 要的 MRU 比台子容量还大时单独说：数据包或 max_mru 配错了，玩家怎么充都凑不够。
// 和平难度不是挡住的理由，那时试炼改走引导、不放回响。
public final class MatrixTrialChecks {

    /** 开始时离台子中心最多几格（「台子 3 格内」：站在台子三格外的那一格脚下离中心约 3.04） */
    public static final double START_RADIUS = 3.5D;
    public static final int SITE_RADIUS = 8;

    private MatrixTrialChecks() {
    }

    // 顺序就是界面提示的先后
    public enum Blocker {
        DISABLED("disabled"),
        MAX_RANK("max_rank"),
        NO_DATA("no_data"),
        RUNNING("running"),
        BUSY("busy"),
        COOLDOWN("cooldown"),
        SOUL_STONE("soul_stone"),
        TOO_FAR("too_far"),
        HEALTH("health"),
        CODEX("codex"),
        SITE_NONE("site_none"),
        SITE_TIER("site_tier"),
        SITE_NOT_YOURS("site_not_yours"),
        SITE_UNKNOWN("site_unknown"),
        SITE_ESPE("site_espe"),
        OFFERINGS("offerings"),
        UBMRU("ubmru"),
        MRU_CAPACITY("mru_capacity"),
        MRU("mru");

        private final String key;

        Blocker(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }
    }

    public enum SiteState {
        NOT_NEEDED("not_needed"),
        OK("ok"),
        NONE("none"),
        TIER("tier"),
        NOT_YOURS("not_yours"),
        UNKNOWN("unknown"),
        ESPE("espe");

        private final String key;

        SiteState(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }
    }

    public record Site(SiteState state, int needTier, int foundTier, int espe, @Nullable PlayerPentacleBlockEntity pentacle) {

        public boolean ok() {
            return state == SiteState.OK || state == SiteState.NOT_NEEDED;
        }
    }

    public record Report(@Nullable MatrixRankData.Entry entry, List<Blocker> blockers, Site site, int @Nullable [] offerings,
                         boolean[] offeringOk, int ubmruNeed, int reserve, int ubmru, int mru, boolean channel) {

        public boolean ready() {
            return blockers.isEmpty();
        }

        @Nullable
        public Blocker first() {
            return blockers.isEmpty() ? null : blockers.get(0);
        }
    }

    // 只读，不扣东西；站点会以玩家身份问一次五芒星那一格，有缓存
    public static Report evaluate(ServerPlayer player, MatrixCrucibleBlockEntity crucible) {
        List<Blocker> blockers = new ArrayList<>();
        IPlayerData data = PlayerDataEvents.get(player);
        int rank = data == null ? 0 : data.getMatrixRank();
        MatrixRankData.Entry entry = rank < MatrixRank.MAX ? MatrixRankData.get(rank + 1) : null;
        if (!MatrixRank.enabled()) {
            blockers.add(Blocker.DISABLED);
        }
        if (rank >= MatrixRank.MAX) {
            blockers.add(Blocker.MAX_RANK);
        } else if (entry == null || data == null) {
            blockers.add(Blocker.NO_DATA);
        }
        MatrixTrials.Trial running = MatrixTrials.trialOf(player.getUUID());
        if (running != null) {
            blockers.add(Blocker.RUNNING);
        }
        UUID locked = crucible.lockedBy();
        if (locked != null && !locked.equals(player.getUUID())) {
            blockers.add(Blocker.BUSY);
        }
        if (data != null && data.getMatrixTrialCooldown() > 0) {
            blockers.add(Blocker.COOLDOWN);
        }
        if (!holdsOwnSoulStone(player)) {
            blockers.add(Blocker.SOUL_STONE);
        }
        if (!near(player, crucible.getBlockPos(), START_RADIUS)) {
            blockers.add(Blocker.TOO_FAR);
        }
        if (player.getHealth() < player.getMaxHealth() * 0.5F) {
            blockers.add(Blocker.HEALTH);
        }
        if (entry == null || data == null) {
            Site none = new Site(SiteState.NOT_NEEDED, -1, -1, 0, null);
            return new Report(entry, List.copyOf(blockers), none, null, new boolean[0], 0, data == null ? 0 : data.getMatrixTrialReserve(),
                    data == null ? 0 : data.getUBMRU(), crucible.getMRUStorage().getMRU(), false);
        }
        if (!MatrixRank.codexSatisfied(data, entry, MatrixRank.peaceful(player.level()))) {
            blockers.add(Blocker.CODEX);
        }
        int needTier = needTier(entry);
        Site site = findSite(player, crucible, needTier, entry.espe());
        switch (site.state()) {
            case NONE -> blockers.add(Blocker.SITE_NONE);
            case TIER -> blockers.add(Blocker.SITE_TIER);
            case NOT_YOURS -> blockers.add(Blocker.SITE_NOT_YOURS);
            case UNKNOWN -> blockers.add(Blocker.SITE_UNKNOWN);
            case ESPE -> blockers.add(Blocker.SITE_ESPE);
            default -> {
            }
        }
        List<ItemStack> slots = crucible.offerings();
        int[] match = matchOfferings(entry.offerings(), slots);
        boolean[] eachOk = new boolean[entry.offerings().size()];
        for (int i = 0; i < eachOk.length; i++) {
            MatrixRankData.Offering offering = entry.offerings().get(i);
            for (ItemStack stack : slots) {
                if (offering.test(stack)) {
                    eachOk[i] = true;
                    break;
                }
            }
        }
        if (match == null) {
            blockers.add(Blocker.OFFERINGS);
        }
        int reserve = data.getMatrixTrialReserve();
        int ubmru = data.getUBMRU();
        if ((long) reserve + Math.max(0, ubmru) < entry.ubmru()) {
            blockers.add(Blocker.UBMRU);
        }
        int mru = crucible.getMRUStorage().getMRU();
        if (entry.mru() > crucible.getMRUStorage().getMaxMRU()) {
            blockers.add(Blocker.MRU_CAPACITY);
        } else if (mru < entry.mru()) {
            blockers.add(Blocker.MRU);
        }
        return new Report(entry, List.copyOf(blockers), site, match, eachOk, entry.ubmru(), reserve, ubmru, mru,
                MatrixTrials.channelMode(player.level()));
    }

    // 数据包只写了 ESPE、没写档位时按 0 档算：ESPE 总得有座五芒星可扣
    public static int needTier(MatrixRankData.Entry entry) {
        return entry.pentacleTier() < 0 && entry.espe() > 0 ? 0 : entry.pentacleTier();
    }

    public static boolean holdsOwnSoulStone(Player player) {
        ItemStack stack = player.getMainHandItem();
        return stack.getItem() instanceof SoulStoneItem && player.getUUID().equals(SoulStoneItem.getOwner(stack));
    }

    public static boolean near(Player player, BlockPos pos, double radius) {
        return player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= radius * radius;
    }

    // 四项四格，回溯就够
    public static int @Nullable [] matchOfferings(List<MatrixRankData.Offering> offerings, List<ItemStack> slots) {
        int[] assigned = new int[offerings.size()];
        boolean[] used = new boolean[slots.size()];
        return assign(offerings, slots, 0, assigned, used) ? assigned : null;
    }

    private static boolean assign(List<MatrixRankData.Offering> offerings, List<ItemStack> slots, int index, int[] assigned, boolean[] used) {
        if (index >= offerings.size()) {
            return true;
        }
        for (int slot = 0; slot < slots.size(); slot++) {
            if (!used[slot] && offerings.get(index).test(slots.get(slot))) {
                used[slot] = true;
                assigned[index] = slot;
                if (assign(offerings, slots, index + 1, assigned, used)) {
                    return true;
                }
                used[slot] = false;
            }
        }
        return false;
    }

    // 档位读五芒星自己记的，它每 40 刻按结构缓存重判一次
    public static Site findSite(ServerPlayer player, MatrixCrucibleBlockEntity crucible, int needTier, int espeNeed) {
        if (needTier < 0) {
            return new Site(SiteState.NOT_NEEDED, -1, -1, 0, null);
        }
        if (!(crucible.getLevel() instanceof ServerLevel level)) {
            return new Site(SiteState.NONE, needTier, -1, 0, null);
        }
        int foundTier = -1;
        boolean anyEligible = false;
        boolean anyUnknown = false;
        PlayerPentacleBlockEntity best = null;
        int bestEspe = -1;
        for (PlayerPentacleBlockEntity pentacle : pentaclesNear(level, crucible.getBlockPos())) {
            int tier = pentacle.getTier();
            if (tier < 0) {
                continue;
            }
            foundTier = Math.max(foundTier, tier);
            if (tier < needTier) {
                continue;
            }
            anyEligible = true;
            ECProtection.Verdict verdict = ownsOrMayEdit(player, pentacle, crucible);
            if (verdict == ECProtection.Verdict.UNKNOWN) {
                anyUnknown = true;
                continue;
            }
            if (verdict == ECProtection.Verdict.DENY) {
                continue;
            }
            int espe = pentacle.effectiveESPE();
            if (espe > bestEspe) {
                best = pentacle;
                bestEspe = espe;
            }
        }
        if (best != null) {
            return new Site(bestEspe >= espeNeed ? SiteState.OK : SiteState.ESPE, needTier, foundTier, bestEspe, best);
        }
        if (anyUnknown) {
            return new Site(SiteState.UNKNOWN, needTier, foundTier, 0, null);
        }
        if (anyEligible) {
            return new Site(SiteState.NOT_YOURS, needTier, foundTier, 0, null);
        }
        return new Site(foundTier < 0 ? SiteState.NONE : SiteState.TIER, needTier, foundTier, 0, null);
    }

    public static ECProtection.Verdict ownsOrMayEdit(ServerPlayer player, PlayerPentacleBlockEntity pentacle, Object caller) {
        UUID owner = ECProtection.actingOwner(pentacle);
        if (owner != null && owner.equals(player.getUUID())) {
            return ECProtection.Verdict.ALLOW;
        }
        if (pentacle.getLevel() == null) {
            return ECProtection.Verdict.DENY;
        }
        return ECProtection.check(player, pentacle.getLevel(), pentacle.getBlockPos(), caller);
    }

    public static List<PlayerPentacleBlockEntity> pentaclesNear(ServerLevel level, BlockPos center) {
        List<PlayerPentacleBlockEntity> out = new ArrayList<>();
        int minX = SectionPos.blockToSectionCoord(center.getX() - SITE_RADIUS);
        int maxX = SectionPos.blockToSectionCoord(center.getX() + SITE_RADIUS);
        int minZ = SectionPos.blockToSectionCoord(center.getZ() - SITE_RADIUS);
        int maxZ = SectionPos.blockToSectionCoord(center.getZ() + SITE_RADIUS);
        double max = (double) SITE_RADIUS * SITE_RADIUS;
        for (int cx = minX; cx <= maxX; cx++) {
            for (int cz = minZ; cz <= maxZ; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof PlayerPentacleBlockEntity pentacle && !be.isRemoved()
                            && be.getBlockPos().distSqr(center) <= max) {
                        out.add(pentacle);
                    }
                }
            }
        }
        return out;
    }

    /**
     * 状态包里淬炼台那一份（{@code MatrixStatus} 的 {@code crucible} 子标签），界面按它画打勾：
     * <pre>
     * ready: bool, blockers: [key…], channel: bool, running: bool（自己正在这台上试炼）, locked: bool（台子被占着）
     * cooldown: int（刻）, health_ok, hand_ok, near_ok: bool
     * site: {state, need_tier, found_tier, espe, espe_need}
     * offerings: [bool…]（每项单看有没有一格满足）, offerings_ok: bool（能一一对上）
     * ubmru_need, reserve, ubmru, mru_need, mru, mru_cap（台子的 MRU 容量）, reserve_cap（下一阶要的 UBMRU = 储备上限）
     * channel_seconds（引导要站多久）
     * </pre>
     */
    public static CompoundTag statusTag(ServerPlayer player, MatrixCrucibleBlockEntity crucible) {
        Report report = evaluate(player, crucible);
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("ready", report.ready());
        ListTag blockers = new ListTag();
        for (Blocker blocker : report.blockers()) {
            blockers.add(net.minecraft.nbt.StringTag.valueOf(blocker.key()));
        }
        tag.put("blockers", blockers);
        tag.putBoolean("channel", report.channel());
        MatrixTrials.Trial trial = MatrixTrials.trialOf(player.getUUID());
        tag.putBoolean("running", trial != null && trial.at(crucible));
        tag.putBoolean("locked", crucible.isLocked());
        IPlayerData data = PlayerDataEvents.get(player);
        tag.putInt("cooldown", data == null ? 0 : data.getMatrixTrialCooldown());
        tag.putBoolean("health_ok", !report.blockers().contains(Blocker.HEALTH));
        tag.putBoolean("hand_ok", !report.blockers().contains(Blocker.SOUL_STONE));
        tag.putBoolean("near_ok", !report.blockers().contains(Blocker.TOO_FAR));
        CompoundTag site = new CompoundTag();
        site.putString("state", report.site().state().key());
        site.putInt("need_tier", report.site().needTier());
        site.putInt("found_tier", report.site().foundTier());
        site.putInt("espe", Math.max(0, report.site().espe()));
        site.putInt("espe_need", report.entry() == null ? 0 : report.entry().espe());
        tag.put("site", site);
        ListTag offerings = new ListTag();
        for (boolean ok : report.offeringOk()) {
            offerings.add(net.minecraft.nbt.ByteTag.valueOf(ok));
        }
        tag.put("offerings", offerings);
        tag.putBoolean("offerings_ok", report.offerings() != null);
        tag.putInt("ubmru_need", report.ubmruNeed());
        tag.putInt("reserve", report.reserve());
        tag.putInt("ubmru", report.ubmru());
        tag.putInt("mru_need", report.entry() == null ? 0 : report.entry().mru());
        tag.putInt("mru", report.mru());
        tag.putInt("mru_cap", crucible.getMRUStorage().getMaxMRU());
        tag.putInt("reserve_cap", MatrixTrials.reserveCap(player));
        tag.putInt("channel_seconds", report.entry() == null ? 0 : MatrixTrials.channelTicks(report.entry().rank()) / 20);
        return tag;
    }
}
