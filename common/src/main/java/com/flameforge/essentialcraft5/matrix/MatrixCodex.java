package com.flameforge.essentialcraft5.matrix;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.entity.HologramEntity;
import com.flameforge.essentialcraft5.entity.boss.BossDamageBudget;
import com.flameforge.essentialcraft5.entity.boss.BossHandOver;
import com.flameforge.essentialcraft5.entity.boss.ECBoss;
import com.flameforge.essentialcraft5.event.damage.DamageStages;
import com.flameforge.essentialcraft5.network.ECNetwork;
import com.flameforge.essentialcraft5.network.S2CMatrixCodexPacket;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECTags;
import com.flameforge.essentialcraft5.util.ECLandedHit;
import com.flameforge.essentialcraft5.util.ECTickPhase;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

// 全息投影、审判庭哨兵是 MISC 类、故意不实现 Enemy（免得只打敌对的线圈、恶魔去打它们），靠首领标签进图谱。
// 宠物、别人补刀不算亲手：它们打过以后自己就成了最后打它的。首领按本场有效伤害份额各记一次，没人够数时退回亲手那名。
// 死亡事件被取消（图腾以外的复活）的不记。矩阵阶关掉是暂停、不毁进度：图谱照记，首杀 UBMRU 不给。
// player/UBMRUEvents 在同一个死亡事件里先调 record，按返回的玩家给首杀 UBMRU；分组不存，按实体标签两端都能算。
public final class MatrixCodex {

    /** 致命一击没有来源实体时，往回看多少刻内是不是这名玩家打的（同原版击杀归属的 100 刻、风之号角的口径） */
    public static final int HAND_WINDOW = 100;
    // 同首领掉落算参战的口径
    public static final float BOSS_SHARE = 0.1F;
    static final int BOSS_SHARE_PERCENT = 10;

    // 首领被移除后自动丢掉；每只生物死亡都来删一次，几个世界可能同时删，所以要同步
    private static final Map<LivingEntity, Ledger> BOSS_DAMAGE = Collections.synchronizedMap(new WeakHashMap<>());

    private MatrixCodex() {
    }

    public enum Group {
        TOTAL("total", null),
        NETHER("nether", ECTags.CODEX_NETHER),
        HOANNA("hoanna", null),
        HOANNA_NATIVES("hoanna_natives", ECTags.HOANNA_NATIVES),
        BOSSES("bosses", Tags.EntityTypes.BOSSES),
        MOD("mod", null),
        END("end", ECTags.CODEX_END),
        EXPEDITION("expedition", ECTags.CODEX_EXPEDITION);

        private final String key;
        @Nullable
        private final TagKey<EntityType<?>> tag;

        Group(String key, @Nullable TagKey<EntityType<?>> tag) {
            this.key = key;
            this.tag = tag;
        }

        public String key() {
            return key;
        }

        public String nameKey() {
            return "matrix_codex." + EssentialCraft5.MODID + ".group." + key;
        }

        @Nullable
        public TagKey<EntityType<?>> tag() {
            return tag;
        }

        public int tagSize() {
            if (tag == null) {
                return -1;
            }
            return BuiltInRegistries.ENTITY_TYPE.getTag(tag).map(set -> set.size()).orElse(0);
        }

        public boolean contains(EntityType<?> type) {
            if (tag != null) {
                return type.is(tag);
            }
            if (this == MOD) {
                ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
                return id != null && EssentialCraft5.MODID.equals(id.getNamespace());
            }
            return true;
        }

        @Nullable
        public static Group byKey(String key) {
            for (Group group : values()) {
                if (group.key.equals(key)) {
                    return group;
                }
            }
            return null;
        }
    }

    public record Counts(Map<Group, Integer> values) {

        public int get(Group group) {
            return values.getOrDefault(group, 0);
        }
    }

    public static boolean countable(LivingEntity entity) {
        if (entity instanceof Player) {
            return false;
        }
        EntityType<?> type = entity.getType();
        if (type.is(ECTags.GROWTH_EXCLUDED)) {
            return false;
        }
        return entity instanceof Enemy || type.getCategory() == MobCategory.MONSTER || type.is(Tags.EntityTypes.BOSSES);
    }

    public static Counts counts(IPlayerData data) {
        Map<Group, Integer> values = new EnumMap<>(Group.class);
        values.put(Group.TOTAL, data.getMatrixCodex().size());
        values.put(Group.HOANNA, data.getMatrixCodexHoanna().size());
        for (String raw : data.getMatrixCodex()) {
            EntityType<?> type = type(raw);
            if (type == null) {
                continue;
            }
            for (Group group : Group.values()) {
                if (group != Group.TOTAL && group != Group.HOANNA && group.contains(type)) {
                    values.merge(group, 1, Integer::sum);
                }
            }
        }
        return new Counts(values);
    }

    // 实体注册表有默认值，不先查会拿到猪
    @Nullable
    public static EntityType<?> type(String raw) {
        ResourceLocation id = ResourceLocation.tryParse(raw);
        return id != null && BuiltInRegistries.ENTITY_TYPE.containsKey(id) ? BuiltInRegistries.ENTITY_TYPE.get(id) : null;
    }

    public static String id(EntityType<?> type) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        return id == null ? "" : id.toString();
    }

    @Nullable
    public static Player handKiller(LivingEntity victim, DamageSource source) {
        Entity attacker = source.getEntity();
        if (attacker != null) {
            return attacker instanceof Player player && !(player instanceof FakePlayer) ? player : null;
        }
        LivingEntity last = victim.getLastHurtByMob();
        if (last instanceof Player player && !(player instanceof FakePlayer)
                && victim.tickCount - victim.getLastHurtByMobTimestamp() <= HAND_WINDOW) {
            return player;
        }
        return null;
    }

    // UBMRUEvents.handleDeath 在死亡事件 LOWEST 里调；矩阵阶关掉时照记、返回空表，不给首杀加成。只在服务端调。
    public static List<Player> record(LivingEntity victim, DamageSource source) {
        Ledger ledger = BOSS_DAMAGE.remove(victim);
        if (!countable(victim)) {
            return List.of();
        }
        boolean enabled = MatrixRank.enabled();
        List<Player> credited = new ArrayList<>();
        if (victim.getType().is(Tags.EntityTypes.BOSSES)) {
            credited.addAll(bossParticipants(victim, ledger));
        }
        if (credited.isEmpty()) {
            Player killer = handKiller(victim, source);
            if (killer != null) {
                credited.add(killer);
            }
        }
        if (credited.isEmpty()) {
            return List.of();
        }
        EntityType<?> type = victim.getType();
        boolean inHoanna = ECHoanna.isHoanna(victim.level());
        List<Player> fresh = new ArrayList<>(credited.size());
        for (Player player : credited) {
            if (player.level() != victim.level() && ECTickPhase.parallel()) {
                // 参战的人已经在别的世界：图谱晚一步记，这一下不算进首杀
                BossHandOver.run(victim.level(), player, () -> add(player, type, inHoanna, !enabled));
                continue;
            }
            if (add(player, type, inHoanna, !enabled) && enabled) {
                fresh.add(player);
            }
        }
        return fresh;
    }

    public static boolean add(Player player, EntityType<?> type, boolean inHoanna) {
        return add(player, type, inHoanna, false);
    }

    // quiet 只压动作栏那句，增量包照发，客户端的图谱保持一致
    public static boolean add(Player player, EntityType<?> type, boolean inHoanna, boolean quiet) {
        IPlayerData data = PlayerDataEvents.get(player);
        String id = id(type);
        if (data == null || id.isEmpty()) {
            return false;
        }
        int max = MatrixConfig.codexMaxEntries();
        boolean newTotal = data.getMatrixCodex().size() < max && data.addMatrixCodex(id);
        boolean newHoanna = inHoanna && data.getMatrixCodexHoanna().size() < max && data.addMatrixCodexHoanna(id);
        if (!newTotal && !newHoanna) {
            return false;
        }
        if (player instanceof ServerPlayer serverPlayer && serverPlayer.connection != null) {
            ECNetwork.sendTo(serverPlayer, S2CMatrixCodexPacket.added(newTotal ? id : null, newHoanna ? id : null));
            if (!quiet) {
                serverPlayer.displayClientMessage(addedMessage(data, type, newTotal), true);
            }
        }
        return newTotal;
    }

    public static Component addedMessage(IPlayerData data, EntityType<?> type, boolean newTotal) {
        Component name = type.getDescription().copy().withStyle(ChatFormatting.WHITE);
        if (!newTotal) {
            return Component.translatable("message.essentialcraft5.matrix_codex.added_hoanna", name, data.getMatrixCodexHoanna().size())
                    .withStyle(ChatFormatting.LIGHT_PURPLE);
        }
        int have = data.getMatrixCodex().size();
        int next = data.getMatrixRank() + 1;
        MatrixRankData.Entry entry = next <= MatrixRank.MAX ? MatrixRankData.get(next) : null;
        int need = entry == null ? 0 : entry.codex().required(Group.TOTAL);
        if (need <= 0) {
            return Component.translatable("message.essentialcraft5.matrix_codex.added_total", name, have)
                    .withStyle(ChatFormatting.LIGHT_PURPLE);
        }
        return Component.translatable("message.essentialcraft5.matrix_codex.added", name, have, need, MatrixRank.rankName(next))
                .withStyle(ChatFormatting.LIGHT_PURPLE);
    }

    public static int clear(Player player) {
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null) {
            return 0;
        }
        int removed = data.clearMatrixCodex();
        resend(player);
        return removed;
    }

    public static void resend(Player player) {
        IPlayerData data = PlayerDataEvents.get(player);
        if (data != null && player instanceof ServerPlayer serverPlayer && serverPlayer.connection != null) {
            ECNetwork.sendTo(serverPlayer, S2CMatrixCodexPacket.full(data));
        }
    }

    public static List<Player> bossParticipants(LivingEntity boss, @Nullable Ledger ledger) {
        if (ledger == null) {
            return List.of();
        }
        float threshold = boss.getMaxHealth() * BOSS_SHARE;
        List<Player> players = new ArrayList<>();
        ledger.dealt.forEach((id, dealt) -> {
            if (dealt + 1.0E-4F < threshold) {
                return;
            }
            Player player = boss.getServer() == null ? null : boss.getServer().getPlayerList().getPlayer(id);
            if (player == null) {
                WeakReference<Player> ref = ledger.who.get(id);
                player = ref == null ? null : ref.get();
            }
            if (player != null && !player.isRemoved()) {
                players.add(player);
            }
        });
        return players;
    }

    public static void noteBossDamage(LivingEntity boss, DamageSource source, float amount) {
        noteBossDamage(boss, source, amount, 0F);
    }

    // 整下被伤害吸收吃掉的一下也算参战
    public static void noteBossDamage(LivingEntity boss, DamageSource source, float amount, float absorbed) {
        float dealt = Math.max(0F, amount);
        float eaten = absorbed > 0F && Float.isFinite(absorbed) ? absorbed : 0F;
        if (!Float.isFinite(dealt) || !(dealt > 0F || eaten > 0F) || !boss.getType().is(Tags.EntityTypes.BOSSES)) {
            return;
        }
        if (!(source.getEntity() instanceof Player player) || player instanceof FakePlayer) {
            return;
        }
        float effective = Math.min(dealt, Math.max(0F, boss.getHealth())) + eaten;
        // 全息投影（含哨兵）的单次封顶在 HologramEvents 里，和这里同是 LivingDamageEvent LOWEST，谁先跑看注册顺序；
        // 这里自己再夹一次，免得别的模组乘过的一大下在封顶之前就被记成参战份额
        if (boss instanceof HologramEntity hologram && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            float cap = hologram.damageCap();
            if (cap > 0F) {
                effective = Math.min(effective, cap);
            }
        }
        if (effective <= 0F) {
            return;
        }
        Ledger ledger = BOSS_DAMAGE.computeIfAbsent(boss, key -> new Ledger());
        ledger.dealt.merge(player.getUUID(), effective, Float::sum);
        ledger.who.put(player.getUUID(), new WeakReference<>(player));
    }

    public static Map<UUID, Float> bossDamage(LivingEntity boss) {
        Ledger ledger = BOSS_DAMAGE.get(boss);
        return ledger == null ? Map.of() : Map.copyOf(ledger.dealt);
    }

    /** 首领本场的伤害记录（只有首领所在世界的线程碰） */
    public static final class Ledger {
        private final Map<UUID, Float> dealt = new HashMap<>();
        private final Map<UUID, WeakReference<Player>> who = new HashMap<>();
    }

    public static List<String> describe(Collection<String> ids) {
        List<String> out = new ArrayList<>(ids.size());
        for (String raw : ids) {
            EntityType<?> type = type(raw);
            out.add(type == null ? raw + "?" : raw);
        }
        return out;
    }

    public static String summary(Counts counts) {
        Map<String, Integer> ordered = new LinkedHashMap<>();
        for (Group group : Group.values()) {
            ordered.put(group.key(), counts.get(group));
        }
        StringBuilder builder = new StringBuilder();
        ordered.forEach((key, value) -> builder.append(builder.isEmpty() ? "" : " ").append(key).append('=').append(value));
        return builder.toString();
    }

    // 死亡结算在 player/UBMRUEvents 里调 record
    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class MatrixCodexEvents {

        private MatrixCodexEvents() {
        }

        // 打实了才记：混合端插件拦下的、护盾整下挡掉的不算
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void matrixCodexBossDamage(LivingDamageEvent.Pre event) {
            LivingEntity boss = event.getEntity();
            if (!boss.level().isClientSide && boss.getType().is(Tags.EntityTypes.BOSSES) && ECLandedHit.landed(event)) {
                float amount = DamageStages.afterAbsorption(event);
                // 本模组首领的单次封顶 / 每秒桶和这里同在 LOWEST，谁先跑看注册顺序：按同一个事件的结算数记（只算一次、只扣一次桶）
                if (boss instanceof ECBoss) {
                    amount = Math.min(amount, BossDamageBudget.resolve(event));
                }
                noteBossDamage(boss, event.getSource(), amount, ECLandedHit.absorbed(event));
            }
        }

        @SubscribeEvent
        public static void matrixCodexServerStopped(ServerStoppedEvent event) {
            BOSS_DAMAGE.clear();
        }
    }
}
