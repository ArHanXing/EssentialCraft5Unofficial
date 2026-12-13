package com.flameforge.essentialcraft5.api;

import com.flameforge.essentialcraft5.registry.ECPentacle;
import net.minecraft.nbt.CompoundTag;

import java.util.List;
import java.util.Set;

/**
 * 随玩家 NBT 存盘，死亡重生时整份复制（原作按 UUID 存，死亡不丢）；服务端改动后调 {@link #markDirty()}，下一个玩家 tick 同步给本人。
 * 腐化效果按字符串 id 存、不存原作序号，读档认不出的原样保留；两份图谱和击杀台账不随普通同步包发，同步包用 {@link #serializeForSync}。
 */
public interface IPlayerData {

    CompoundTag serializeNBT();

    void deserializeNBT(CompoundTag tag);

    /** 矩阵伤害（原作字段名 damage / overhaulDamage），累积到一定量后抽腐化效果。 */
    int getMatrixDamage();

    void setMatrixDamage(int value);

    int getRadiation();

    void setRadiation(int value);

    /** 风之关系点数：攒满 3500 才能用风之石板开 Hoanna 传送门。 */
    int getWindPoints();

    void setWindPoints(int value);

    boolean isWindbound();

    void setWindbound(boolean value);

    /** UBMRU：击杀生物获得，饰品和矩阵换能器消耗。 */
    int getUBMRU();

    void setUBMRU(int value);

    /** {@code sync} 为假时只改值、不标记同步，给矩阵容量每秒的自然换入用；别的地方一律用单参版本。 */
    default void setUBMRU(int value, boolean sync) {
        setUBMRU(value);
    }

    /** 矩阵类型，对应原作 EnumMatrixType 的序号：0 空、1 混沌、2 冰冻、3 魔法、4 暗影。 */
    int getMatrixType();

    void setMatrixType(int value);

    /** 身上的腐化效果 id，按得到的先后排；只读视图（要改用下面几个方法） */
    List<String> getCorruptionEffects();

    boolean hasCorruptionEffect(String id);

    /** 加一个效果（放到最后）。已经有了、或 id 为空时不加，返回 false */
    boolean addCorruptionEffect(String id);

    boolean removeCorruptionEffect(String id);

    int clearCorruptionEffects();

    /**
     * 打开过的最高档灵魂五芒星，−1 = 还没打开过；只升不降。
     * 默认实现给别的实现类兜底，当成全都解锁。
     */
    default int getPentacleTier() {
        return ECPentacle.MAX_TIER;
    }

    default void setPentacleTier(int value) {
    }

    /** 抽中一个效果以后还要跳过几次抽取（每分钟一次，在线时才走） */
    default int getCorruptionCooldown() {
        return 0;
    }

    default void setCorruptionCooldown(int value) {
    }

    default int getWindWishes() {
        return 0;
    }

    default void setWindWishes(int value) {
    }

    /** 当前的风之心愿（副本），没有时是空标签；字段的含义由 {@code player/WindWishes} 解释，这里只管存。 */
    default CompoundTag getWindWish() {
        return new CompoundTag();
    }

    /**
     * 换掉当前心愿。{@code sync} 为假时只改存盘的值、不标记同步（每秒推进的进度不值得每秒发一个包，客户端只要知道给出 / 完成 / 过期）。
     */
    default void setWindWish(CompoundTag wish, boolean sync) {
    }

    default long getWindHornCooldown() {
        return 0L;
    }

    default void setWindHornCooldown(long gameTime) {
    }

    /** 矩阵后遗症还剩多少 tick，没有时 0。后遗症不做成药水效果，牛奶清不掉；怎么走见 {@code corruption/Afflictions}。 */
    default int getAfflictionTicks(String id) {
        return 0;
    }

    default int getAfflictionLevel(String id) {
        return 0;
    }

    default void setAffliction(String id, int ticks, int level) {
    }

    default Set<String> getAfflictionIds() {
        return Set.of();
    }

    /** 每项减 1 tick、走完的去掉（不标记同步，两边各自减）；有走完的返回 true */
    default boolean tickAfflictions() {
        return false;
    }

    default int clearAfflictions() {
        return 0;
    }

    int MAX_MATRIX_RANK = 9;

    /** 矩阵阶 0~9，只靠试炼突破。别的模块读阶用 {@link MatrixRanks#get}，门、回报的判定用矩阵框架自己的接口。 */
    default int getMatrixRank() {
        return 0;
    }

    default void setMatrixRank(int rank) {
    }

    /**
     * 矩阵图谱：亲手杀过的敌对生物种类（实体类型 id 字符串，按记下的先后排；只读视图，键 {@code matrix_codex}）。
     * <b>不随普通同步包发</b>（{@link #serializeForSync}），改了要另发 {@code network/S2CMatrixCodexPacket}；
     * 增删都不标记同步。条目上限由矩阵框架按配置管，这里不限。
     */
    default Set<String> getMatrixCodex() {
        return Set.of();
    }

    default Set<String> getMatrixCodexHoanna() {
        return Set.of();
    }

    default boolean addMatrixCodex(String entityTypeId) {
        return false;
    }

    default boolean addMatrixCodexHoanna(String entityTypeId) {
        return false;
    }

    default int clearMatrixCodex() {
        return 0;
    }

    /** 矩阵容量里存着的 MRU（键 {@code matrix_pool}）。死亡清零（{@code PlayerDataEvents.clone}），换维度、下线不清 */
    default int getMatrixPool() {
        return 0;
    }

    /**
     * {@code sync} 为假时只改值、不标记同步，用在每秒的自然换入上，不然每个玩家每秒收一整包；
     * 消耗、死亡清零、指令改的传真。
     */
    default void setMatrixPool(int value, boolean sync) {
    }

    default boolean isMatrixPoolAbsorb() {
        return true;
    }

    default void setMatrixPoolAbsorb(boolean value) {
    }

    /** 试炼失败后的冷却，剩余刻数（键 {@code matrix_trial_cooldown}；在线时每刻减 1，退出重进不清） */
    default int getMatrixTrialCooldown() {
        return 0;
    }

    default void setMatrixTrialCooldown(int ticks) {
    }

    /** 试炼储备：存进来的 UBMRU，只能花在试炼上（键 {@code matrix_trial_reserve}；死亡不丢） */
    default int getMatrixTrialReserve() {
        return 0;
    }

    default void setMatrixTrialReserve(int value) {
    }

    /** 契约之誉：和恶魔做成一笔交易 +1（键 {@code demon_standing}；死亡、换维度保留） */
    default int getDemonStanding() {
        return 0;
    }

    default void setDemonStanding(int value) {
    }

    enum BudgetKind {
        ARMOR("armor"),
        WEAPON("weapon");

        private final String key;

        BudgetKind(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }
    }

    default float getAttunementBudget(BudgetKind kind) {
        return 0F;
    }

    /**
     * 改预算（夹到 ≥ 0）。{@code sync} 为假是「安静地改」，用在在线自然增长上：只在跨过整 {@code PlayerData.BUDGET_SYNC_STEP} 点时标记同步；
     * 被消耗、指令改的传真。上限由同调框架按配置管，这里不限。
     */
    default void setAttunementBudget(BudgetKind kind, float value, boolean sync) {
    }

    /** 宅男过载屏障的冷却，剩余刻数（键 {@code attunement_overload_cd}；在线时每刻减 1，退出重进不清） */
    default int getAttunementOverloadCooldown() {
        return 0;
    }

    default void setAttunementOverloadCooldown(int ticks) {
    }

    /**
     * 两个冷却（试炼、过载屏障）各减 1 刻，不标记同步；有走完（变成 0）的返回 true。
     * 由 {@code PlayerDataEvents} 在服务端每刻调一次，模块不用自己减。
     */
    default boolean tickCooldowns() {
        return false;
    }

    /**
     * 怪物击杀台账，只在服务端，不随普通同步包发，客户端永远是空的。
     * 返回存着的标签本身，台账直接读写它，改了不用标记同步。
     */
    default CompoundTag getMobLedger() {
        return new CompoundTag();
    }

    default void setMobLedger(CompoundTag ledger) {
    }

    /** 打倒过的首领种类，天灾之心「每人第一次打倒多给一份」用；随普通同步包发。 */
    default Set<String> getBossFirstKills() {
        return Set.of();
    }

    default boolean addBossFirstKill(String entityTypeId) {
        return false;
    }

    /**
     * 渊盐冷却到期时的主世界 gameTime，0 = 没在冷却；只在服务端用。
     * 要和 {@code server.overworld().getGameTime()} 比，混合端插件建的世界和主世界的 gameTime 不一样。
     */
    default long getAbyssalSaltCooldownEnd() {
        return 0L;
    }

    default void setAbyssalSaltCooldownEnd(long overworldGameTime) {
    }

    /**
     * 首领每日领奖记录：首领实体 id → 最后一次领奖的游戏日序号，怎么比见 {@code BossDaily}。
     * 返回存着的标签本身，原地改就会进存档；只在服务端用，不随普通同步包发。
     */
    default CompoundTag getBossDaily() {
        return new CompoundTag();
    }

    default void setBossDaily(CompoundTag daily) {
    }

    /** 普通同步包发的那份：去掉两份图谱和只在服务端的击杀台账、渊盐冷却、首领每日领奖。 */
    default CompoundTag serializeForSync() {
        return serializeNBT();
    }

    /** 客户端收普通同步包：包里没有的图谱保留本地那份 */
    default void deserializeSync(CompoundTag tag) {
        deserializeNBT(tag);
    }

    boolean isDirty();

    void markDirty();

    void clearDirty();
}
