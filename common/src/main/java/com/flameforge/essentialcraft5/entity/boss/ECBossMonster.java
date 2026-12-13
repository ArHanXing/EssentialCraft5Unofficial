package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.entity.mob.ECMonster;
import com.flameforge.essentialcraft5.registry.ECBossFramework;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 名单、封顶、掉落是组件，受伤规矩走事件，不继承这个类、自己实现 ECBoss 的首领也是同一套
// 和平难度不走原版的直接删除，交给名单，好让子类在 endBoss 里退还东西；技能实体不存盘
// 首领没有精英：生成时不掷，存档里的 variant 读回来也不算
public abstract class ECBossMonster extends ECMonster implements ECBoss, BossHealthGuard.Guarded {

    private static final String TAG_ROSTER = "boss_roster";

    private final BossTier tier;
    private final BossRoster roster;
    private final BossDamageBudget budget = new BossDamageBudget();
    // 构造期间还是 null：父类构造器里就会 setHealth
    private final BossHealthGuard healthGuard = new BossHealthGuard();
    private final BossSkillSlots skills = new BossSkillSlots();
    private boolean defeated;
    private boolean defeatedByPlayers;
    @Nullable
    private List<ServerPlayer> rewardWinners;

    protected ECBossMonster(EntityType<? extends ECBossMonster> type, Level level, BossTier tier, BossEvent.BossBarColor barColor) {
        super(type, level);
        this.tier = tier;
        this.roster = new BossRoster(this, barColor);
    }

    @Override
    public BossTier bossTier() {
        return tier;
    }

    @Override
    public BossRoster bossRoster() {
        return roster;
    }

    @Override
    public BossDamageBudget bossBudget() {
        return budget;
    }

    @Override
    public BossHealthGuard healthGuard() {
        return healthGuard;
    }

    @Override
    public BossDamageBudget guardBudget() {
        return budget;
    }

    @Override
    public BossDamageBudget.Limits guardLimits() {
        BossDamageBudget.Limits limits = effectiveLimits();
        return tier.usesBucket() ? limits : limits.withoutBucket();
    }

    @Override
    public void setHealth(float health) {
        if (healthGuard == null || level().isClientSide) {
            super.setHealth(health);
            return;
        }
        healthGuard.set(this, this, health);
    }

    protected void setHealthUnguarded(float health) {
        if (healthGuard == null || level().isClientSide) {
            super.setHealth(health);
            return;
        }
        healthGuard.unguarded(this, health);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (healthGuard != null && BossHealthGuard.isHealth(key) && !level().isClientSide) {
            healthGuard.observe(this, this);
        }
    }

    @Override
    public void tick() {
        if (healthGuard != null && !level().isClientSide) {
            healthGuard.observe(this, this);
        }
        super.tick();
    }

    public BossSkillSlots skills() {
        return skills;
    }

    @Override
    public boolean isSkillTarget(@Nullable LivingEntity target) {
        return BossRules.isSkillTarget(this, target);
    }

    @Override
    public boolean hasEliteVariant() {
        return false;
    }

    @Override
    public void endBoss(BossEnd reason) {
        dissipate();
    }

    public void dissipate() {
        if (isRemoved()) {
            return;
        }
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.POOF, getX(), getY() + getBbHeight() * 0.5D, getZ(), 24,
                    getBbWidth() * 0.5D, getBbHeight() * 0.4D, getBbWidth() * 0.5D, 0.02D);
            server.playSound(null, getX(), getY(), getZ(), ECBossFramework.SOUND_DISSIPATE.get(), SoundSource.HOSTILE, 1.5F, 1F);
        }
        skills.discardAll();
        discard();
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        serverBossStep();
    }

    public void serverBossStep() {
        roster.tick();
    }

    @Override
    public void die(DamageSource source) {
        if (healthGuard != null && !level().isClientSide) {
            // 先对一遍生命（绕开 set 直接改数据项、紧接着调 die() 的写法），生命没真扣到 0 就不算死，也不掉落
            healthGuard.observe(this, this);
            if (healthGuard.refusesDeath(this)) {
                return;
            }
        }
        boolean wasDead = dead;
        int hurtByPlayerTime = lastHurtByPlayerTime;
        Player hurtByPlayer = lastHurtByPlayer;
        boolean revoked = !wasDead && revokesPlayerCredit(source);
        if (revoked) {
            // 原版的掉落、经验、killed_by_player 都只看「100 刻内有没有玩家打过」，这里先抹掉，三样一起按没有玩家参与算
            lastHurtByPlayerTime = 0;
            lastHurtByPlayer = null;
        }
        boolean byPlayer = lastHurtByPlayerTime > 0;
        super.die(source);
        if (revoked && !dead) {
            lastHurtByPlayerTime = hurtByPlayerTime;
            lastHurtByPlayer = hurtByPlayer;
        }
        if (wasDead || !dead || defeated || !(level() instanceof ServerLevel)) {
            return;
        }
        defeated = true;
        if (byPlayer && rewardsAllowed()) {
            defeatedByPlayers = true;
            List<ServerPlayer> winners = rewardWinners(true);
            BossLoot.recordVictory(this, winners);
            onBossDefeated(winners);
        }
        skills.discardAll();
        roster.bar().removeAllPlayers();
    }

    // 绕过无敌、又不是参战真玩家打的致死一下，100 刻内有人打过也不算玩家打倒的：
    // 故意弄进虚空再用指令补一下，只能拿回失败的退还
    public static boolean revokesPlayerCredit(DamageSource source) {
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        return !(source.getEntity() instanceof ServerPlayer player && ECProtection.isRealPlayer(player) && BossRules.fighting(player));
    }

    protected boolean rewardsAllowed() {
        return true;
    }

    @Override
    protected boolean shouldDropLoot() {
        return rewardsAllowed() && super.shouldDropLoot();
    }

    @Override
    public boolean shouldDropExperience() {
        return rewardsAllowed() && super.shouldDropExperience();
    }

    public boolean defeatedByPlayers() {
        return defeatedByPlayers;
    }

    @Override
    protected void dropFromLootTable(DamageSource source, boolean byPlayer) {
        if (level() instanceof ServerLevel server) {
            BossLoot.distribute(this, bossLootTable(server), source, byPlayer, rewardWinners(byPlayer));
        }
    }

    // 同一次死亡只选一次：掉落在 super.die 里先分、首杀和异兽录后记，两边必须是同一批人
    protected final List<ServerPlayer> rewardWinners(boolean byPlayer) {
        if (!byPlayer || !rewardsAllowed()) {
            return BossLoot.winners(this);
        }
        if (rewardWinners == null) {
            rewardWinners = List.copyOf(selectRewardWinners(BossLoot.winners(this)));
        }
        return rewardWinners;
    }

    // 一次死亡只调一次：每人每日一份的首领在这里滤掉今天领过的、给剩下的记上今天
    protected List<ServerPlayer> selectRewardWinners(List<ServerPlayer> qualified) {
        return qualified;
    }

    protected LootTable bossLootTable(ServerLevel server) {
        return server.getServer().reloadableRegistries().getLootTable(getLootTable());
    }

    public boolean defeated() {
        return defeated;
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        roster.attach();
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        roster.detach();
        if (!level().isClientSide) {
            skills.discardAll();
        }
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        roster.bar().setName(getDisplayName());
    }

    @Override
    public boolean removeWhenFarAway(double distanceSquared) {
        return false;
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }

    @Override
    public boolean canPickUpLoot() {
        return false;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return !tier.immovable() && super.isPushable();
    }

    @Override
    public boolean isPushedByFluid() {
        return !tier.immovable() && super.isPushedByFluid();
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return BossRules.effectAllowed(this, effect) && super.canBeAffected(effect);
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return !tier.environmentImmune() && super.causeFallDamage(distance, multiplier, source);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        CompoundTag rosterTag = new CompoundTag();
        roster.save(rosterTag);
        tag.put(TAG_ROSTER, rosterTag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        roster.load(tag.getCompound(TAG_ROSTER));
        budget.reset();
        healthGuard.reset();
        if (tag.contains(TAG_ROSTER, Tag.TAG_COMPOUND)) {
            roster.bar().setName(getDisplayName());
        }
    }
}
