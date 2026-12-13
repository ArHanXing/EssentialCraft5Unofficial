package com.flameforge.essentialcraft5.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.api.MRUResistance;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.corruption.CorruptionTicker;
import com.flameforge.essentialcraft5.effect.RadiationEffect;
import com.flameforge.essentialcraft5.item.creative.CreativeWardItem;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECBaubles;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECHoannaHazards;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraftforge.common.util.FakePlayer;

/**
 * 海纳尔辐射（原作 {@code RadiationManager}，78 行）：剂量存在玩家数据 {@code PlayerData.radiation}
 * （已存盘、死亡不丢、变化后 10 tick 内同步给本人）。压生命上限直接按剂量算（{@link #pulse}），不挂药水效果。
 * <p>
 * 每 {@value #CYCLE} tick 结算一次（{@code HoannaHazards.tickPlayer}，按玩家 tickCount 天然错开）：
 * <ol>
 *   <li><b>积累</b>（在海纳尔、不是创造 / 旁观、{@code general.radiation.enabled}）：{@code floor((区块底数 + 群系加成) × 海纳尔辐射易伤)}，
 *       戴 μ 指环再 +{@value #MU_GAIN}（不乘易伤，原作 {@code ItemBaublesSpecial} L162 每 tick +1）。</li>
 *   <li><b>消退</b>（加完以后剂量 &gt; 0）：在海纳尔 −{@value #DECAY_IN_HOANNA}，不在 −{@value #DECAY_OUTSIDE}；不在海纳尔又戴 λ 指环再 −{@value #LAMBDA_PURGE}
 *       （原作 L156 每 tick −3）。</li>
 *   <li><b>收尾</b>：撤掉旧版留在身上的「辐射」药水效果，剂量 &gt; 0 时补手册步骤（{@link #refresh}）。</li>
 * </ol>
 * 等级（放大值）= 剂量 / {@value #PER_LEVEL}。原作是按剂量挂一个无限时长的「辐射」药水效果，由效果每 tick 压生命上限；
 * 那样不死图腾、/effect clear、净化类饰品、「免疫负面效果」的模组都能把它去掉或拦下，而剂量还在。现在改成服务端每 tick 直接按剂量判
 * （{@link #pulse}，判法同原作），客户端在快捷栏左边画图标（{@code client/AfflictionHud}），什么都去不掉，只能等剂量退下去。
 * 区块底数照原作 {@code new Random(Long.parseLong(|cx|×128 + "" + |cz|×128)).nextInt(6)}，改成不拼字符串、不 new Random 的等价算法
 * （{@link #chunkBase}，两端都能算，客户端显示「此地 +N / 秒」用）；群系加成走两个群系标签（数据包可调）：
 * {@link #PLUS_2}（海纳尔沙漠 +2）、{@link #PLUS_6}（恐惧之地 +6），原作按群系对象比较。
 * <p>
 * 剂量上限 {@value #MAX}（等级 ≤ 100，放大值一个字节放得下；原作没有上限，ξ 打人能把 int 加爆成负数），所有写入夹在 [0, MAX]；
 * FakePlayer 读 0、写忽略（同原作）。
 */
public final class Radiation {

    public static final int PER_LEVEL = 10_000;
    public static final int MAX = 1_000_000;
    public static final int CYCLE = 20;
    public static final int DECAY_IN_HOANNA = 1;
    public static final int DECAY_OUTSIDE = 5;
    public static final int LAMBDA_PURGE = 60;
    public static final int MU_GAIN = 20;
    public static final int CHUNK_BASE_BOUND = 6;

    public static final TagKey<Biome> PLUS_2 = TagKey.create(Registries.BIOME, EssentialCraft5.id("hoanna_radiation_plus_2"));
    public static final TagKey<Biome> PLUS_6 = TagKey.create(Registries.BIOME, EssentialCraft5.id("hoanna_radiation_plus_6"));

    private static final long LCG_MULTIPLIER = 0x5DEECE66DL;
    private static final long LCG_ADDEND = 0xBL;
    private static final long LCG_MASK = (1L << 48) - 1;

    private Radiation() {
    }

    public static int get(Player player) {
        if (player instanceof FakePlayer) {
            return 0;
        }
        IPlayerData data = PlayerDataEvents.get(player);
        return data == null ? 0 : data.getRadiation();
    }

    public static int set(Player player, long dose) {
        if (player instanceof FakePlayer) {
            return 0;
        }
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null) {
            return 0;
        }
        int value = clamp(dose);
        data.setRadiation(value);
        return value;
    }

    // amount 先夹到 [−MAX, MAX] 再加：调用方传 Long.MAX_VALUE 之类的巨大值时，原剂量 > 0 也不会 long 溢出成负数、被夹成 0
    public static int add(Player player, long amount) {
        if (player instanceof FakePlayer) {
            return 0;
        }
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null) {
            return 0;
        }
        // 带着无尽护佑护符（只放创造栏，item/creative/CreativeWardItem）时剂量保持 0：毒雾、ξ 命中都加不上去
        if (CreativeWardItem.protects(player)) {
            if (data.getRadiation() != 0) {
                data.setRadiation(0);
            }
            return 0;
        }
        int value = sum(data.getRadiation(), amount);
        data.setRadiation(value);
        return value;
    }

    // 易伤和普通辐射积累同一条链，已含盔甲、饰品、古卷、矩阵阶和虚空全套的倍率，所以 floor 0.5 就是任何盔甲都至少吃一半。
    // 客户端、假玩家、创造 / 旁观、辐射关掉、带无尽护佑护符时什么都不加，同普通辐射积累的口径。
    public static int addFloored(Player player, long base, float floor) {
        if (!(player instanceof ServerPlayer) || player instanceof FakePlayer) {
            return get(player);
        }
        if (base <= 0L || player.isCreative() || player.isSpectator() || !HoannaHazardsConfig.radiationEnabled()) {
            return get(player);
        }
        return add(player, flooredAmount(base, MRUResistance.vulnerability(player, MRUResistance.Type.HOANNA_RADIATION), floor));
    }

    // 非有限的易伤按 1 算
    public static long flooredAmount(long base, float vulnerability, float floor) {
        float v = Float.isFinite(vulnerability) ? Math.max(0F, vulnerability) : 1F;
        float f = Float.isFinite(floor) ? Math.max(0F, floor) : 0F;
        long amount = Math.round((double) Math.max(0L, base) * Math.max(v, f));
        return Math.min(MAX, amount);
    }

    public static int sum(int dose, long amount) {
        long bounded = Math.max(-(long) MAX, Math.min(MAX, amount));
        return clamp((long) dose + bounded);
    }

    public static int clamp(long dose) {
        return (int) Math.max(0L, Math.min(MAX, dose));
    }

    public static int level(int dose) {
        return Math.max(0, dose) / PER_LEVEL;
    }

    // 原作是 new Random(Long.parseLong(|cx|×128 + "" + |cz|×128)).nextInt(6)，这里不拼字符串、不 new Random，按同一个种子走一次线性同余。
    // 核对值是真 java.util.Random 跑的：(0,0)=0、(1,0)=2、(0,1)=1、(−1,0)=2、(5,−3)=1、(−1234,5678)=1、(1875000,1875000)=1。
    public static int chunkBase(int chunkX, int chunkZ) {
        long a = Math.abs((long) chunkX) * 128L;
        long b = Math.abs((long) chunkZ) * 128L;
        long multiplier = 10L;
        while (multiplier <= b) {
            multiplier *= 10L;
        }
        long seed = ((a * multiplier + b) ^ LCG_MULTIPLIER) & LCG_MASK;
        while (true) {
            seed = (seed * LCG_MULTIPLIER + LCG_ADDEND) & LCG_MASK;
            int bits = (int) (seed >>> 17);
            int value = bits % CHUNK_BASE_BOUND;
            if (bits - value + (CHUNK_BASE_BOUND - 1) >= 0) {
                return value;
            }
        }
    }

    public static int biomeBonus(Holder<Biome> biome) {
        int bonus = 0;
        if (biome.is(PLUS_2)) {
            bonus += 2;
        }
        if (biome.is(PLUS_6)) {
            bonus += 6;
        }
        return bonus;
    }

    // 照原作 (int)(rndRad * getGenResistance(2, player))：float 乘、截断
    public static int gain(int chunkBase, int biomeBonus, float vulnerability) {
        return Math.max(0, (int) ((chunkBase + biomeBonus) * vulnerability));
    }

    // λ 在海纳尔里无效，这里再判一次
    public static int step(int dose, int gain, boolean inHoanna, boolean lambda) {
        long next = (long) dose + gain;
        if (next > 0) {
            next -= inHoanna ? DECAY_IN_HOANNA : DECAY_OUTSIDE;
        }
        if (lambda && !inHoanna) {
            next -= LAMBDA_PURGE;
        }
        return clamp(next);
    }

    // 两端都能调：客户端用同步过来的群系标签、饰品、盔甲算，给背包里的「此地 +N / 秒」用
    public static int gainHere(Player player) {
        Level level = player.level();
        if (!ECHoanna.isHoanna(level) || player.isCreative() || player.isSpectator() || !HoannaHazardsConfig.radiationEnabled()
                || CreativeWardItem.protects(player)) {
            return 0;
        }
        int base = chunkBase(player.chunkPosition().x, player.chunkPosition().z);
        int bonus = biomeBonus(level.getBiome(player.blockPosition()));
        int gain = gain(base, bonus, MRUResistance.vulnerability(player, MRUResistance.Type.HOANNA_RADIATION));
        if (CuriosCompat.has(player, ECBaubles.HOANNA_ATTUNED)) {
            gain += MU_GAIN;
        }
        return gain;
    }

    public static int netPerCycle(Player player, int dose) {
        boolean inHoanna = ECHoanna.isHoanna(player.level());
        boolean lambda = !inHoanna && dose > 0 && CuriosCompat.has(player, ECBaubles.PURGES_RADIATION);
        return step(dose, gainHere(player), inHoanna, lambda) - dose;
    }

    public static int tick(Player player, IPlayerData data, boolean inHoanna) {
        int dose = data.getRadiation();
        int gain = inHoanna ? gainHere(player) : 0;
        boolean lambda = !inHoanna && dose > 0 && CuriosCompat.has(player, ECBaubles.PURGES_RADIATION);
        int next = CreativeWardItem.protects(player) ? 0 : step(dose, gain, inHoanna, lambda);
        if (next != dose) {
            data.setRadiation(next);
        }
        refresh(player, next);
        return next;
    }

    public static void refresh(Player player) {
        refresh(player, get(player));
    }

    // 旧存档身上可能还挂着「辐射」药水效果，现在不再加，留着只会在效果栏里多一个「∞」。
    // 剂量 > 0 时补手册步骤：它原本靠身上出现辐射效果的进度条件触发。
    public static void refresh(Player player, int dose) {
        MobEffect legacy = ECHoannaHazards.RADIATION.get();
        if (player.hasEffect(legacy)) {
            player.removeEffect(legacy);
        }
        if (dose > 0 && player instanceof ServerPlayer serverPlayer && HoannaHazardsConfig.radiationEnabled()) {
            CorruptionTicker.award(serverPlayer, ECHoannaHazards.GUIDE_RADIATION);
        }
    }

    // 判法和原作药水效果的每 tick 判定一样：nextInt(16) < 放大值时把生命压到上限，戴 δ 压的级数减半
    public static boolean pulse(Player player) {
        if (player instanceof FakePlayer || !player.isAlive()) {
            return false;
        }
        int amplifier = level(get(player));
        if (amplifier <= 0 || !HoannaHazardsConfig.radiationEnabled() || !RadiationEffect.hits(player.getRandom(), amplifier)) {
            return false;
        }
        RadiationEffect.capHealth(player, amplifier);
        return true;
    }
}
