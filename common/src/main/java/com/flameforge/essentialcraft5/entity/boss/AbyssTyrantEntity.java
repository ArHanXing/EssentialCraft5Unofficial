package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.entity.anim.MobAnimStates;
import com.flameforge.essentialcraft5.network.S2CBossWarningPacket;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECSunkenDistrict;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.SmoothSwimmingLookControl;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.goal.TryFindWaterGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

// 拉回 / 脱战从祭坛量；它离出生点 HOME_RANGE 格以外或离祭坛超过 leashRange 就游回去，贴着它打的人不会因为它游远了被拽回穹顶
// 漩涡只改速度、不传送，只拉名单里在水里的参战者；穹顶里是空气，站在里面的不受影响。不改方块、不生成水流
// 每名玩家每游戏日只领一份，不分哪座沉城：按主世界日序号 + gameTime 记，/time 往回拨不多给，锁了日夜也是满 24 000 刻算新的一天
// 刷怪蛋放出来的没有祭坛：拉回落点按首领脚下找，也不游回去
public class AbyssTyrantEntity extends ECBossMonster {

    public static final int VORTEX_COLOR = 0x3CC8C0;

    public static final int ANIM_BITE = 0;
    public static final int ANIM_VORTEX = 1;

    public static final String DAILY_KEY = EssentialCraft5.MODID + ":abyss_tyrant";

    // 要包得住领主自己的活动范围加上咬得到它的距离，不然下水贴着它打的人一游出去就被拽回穹顶
    public static final double PULL_RANGE = 28D;
    public static final double ESCAPE_RANGE = 56D;
    // 留给追着它打的人
    public static final double LEASH_MARGIN = 6D;

    public static final float PER_HIT_CAP = 25F;
    public static final float PER_SECOND_CAP = 0F;

    public static final double HOME_RANGE = 14D;
    // 穹顶外壳（半径 9）外再留 3 格
    public static final double MIN_LEASH = 12D;
    // 原版按空气值正好等于 −20 结算溺水伤害，多扣会跳过那一格
    public static final int AIR_FLOOR = -19;

    private static final String TAG_ALTAR = "altar";
    private static final String TAG_HOME = "home";
    private static final String TAG_VORTEX_CLOCK = "vortex_clock";
    private static final String TAG_VORTEX_LEFT = "vortex_left";

    public final MobAnimStates anims = new MobAnimStates(2).channel(ANIM_BITE, 1).channel(ANIM_VORTEX, 1);

    @Nullable
    private BlockPos altar;
    @Nullable
    private Vec3 home;
    private int vortexClock;
    private int vortexLeft;

    public AbyssTyrantEntity(EntityType<? extends AbyssTyrantEntity> type, Level level) {
        super(type, level, BossTier.BOSS, BossEvent.BossBarColor.BLUE);
        this.xpReward = 60;
        this.moveControl = new SmoothSwimmingMoveControl(this, 85, 10, 0.02F, 0.1F, true);
        this.lookControl = new SmoothSwimmingLookControl(this, 10);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 200.0D)
                .add(Attributes.ARMOR, 10.0D)
                .add(Attributes.ATTACK_DAMAGE, 14.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.3D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.FOLLOW_RANGE, 40.0D);
    }

    public void applyConfiguredAttributes() {
        ECSunkenDistrict.Config.Values cfg = ECSunkenDistrict.Config.values();
        setBase(Attributes.MAX_HEALTH, cfg.maxHealth());
        setBase(Attributes.ARMOR, cfg.armor());
        setBase(Attributes.ATTACK_DAMAGE, cfg.biteDamage());
        setHealth(getMaxHealth());
    }

    private void setBase(Attribute attribute, double value) {
        AttributeInstance instance = getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    public void prepareSummon(BlockPos altarPos, Vec3 spawn) {
        this.altar = altarPos.immutable();
        this.home = spawn;
    }

    @Nullable
    public BlockPos altar() {
        return altar;
    }

    @Override
    public BossDamageBudget.Limits bossLimits() {
        return new BossDamageBudget.Limits((float) ECSunkenDistrict.Config.values().perHitCap(), PER_SECOND_CAP);
    }

    @Override
    public BossRoster.Settings rosterSettings() {
        ECSunkenDistrict.Config.Values cfg = ECSunkenDistrict.Config.values();
        return BossRoster.Settings.arena(cfg.pullRange(), cfg.escapeRange());
    }

    @Override
    @Nullable
    public BlockPos arenaFloor() {
        return altar;
    }

    @Override
    protected List<ServerPlayer> selectRewardWinners(List<ServerPlayer> qualified) {
        if (!ECSunkenDistrict.Config.values().dailyLimit() || !(level() instanceof ServerLevel server)) {
            return qualified;
        }
        return claimDaily(qualified, BossDaily.now(server.getServer()));
    }

    public static List<ServerPlayer> claimDaily(List<ServerPlayer> qualified, BossDaily.Stamp now) {
        List<ServerPlayer> out = new ArrayList<>(qualified.size());
        for (ServerPlayer player : qualified) {
            IPlayerData data = PlayerDataEvents.get(player);
            if (data == null) {
                continue;
            }
            if (!mayClaim(data, now)) {
                player.sendSystemMessage(Component.translatable("message.essentialcraft5.abyss_tyrant.claimed_today").withStyle(ChatFormatting.GRAY));
                continue;
            }
            BossDaily.mark(data.getBossDaily(), DAILY_KEY, now);
            out.add(player);
        }
        return out;
    }

    public static boolean mayClaim(IPlayerData data, BossDaily.Stamp now) {
        return !BossDaily.usedToday(data.getBossDaily(), DAILY_KEY, now);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WaterBoundPathNavigation(this, level);
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public MobType getMobType() {
        return MobType.WATER;
    }

    @Override
    public int getMaxHeadXRot() {
        return 1;
    }

    @Override
    public int getMaxHeadYRot() {
        return 1;
    }

    @Override
    public void travel(Vec3 input) {
        if (isEffectiveAi() && isInWater()) {
            moveRelative(getSpeed(), input);
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(0.9D));
            if (getTarget() == null) {
                setDeltaMovement(getDeltaMovement().add(0D, -0.005D, 0D));
            }
        } else {
            super.travel(input);
        }
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new TryFindWaterGoal(this));
        goalSelector.addGoal(1, new ReturnHomeGoal());
        goalSelector.addGoal(2, new BiteGoal());
        goalSelector.addGoal(4, new RandomSwimmingGoal(this, 1.0D, 10));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false, LivingEntity::isInWater));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        tickVortex();
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (!anims.handle(id, tickCount)) {
            super.handleEntityEvent(id);
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit) {
            anims.play(this, ANIM_BITE);
            playSound(ECSunkenDistrict.SOUND_TYRANT_BITE.get(), 1.5F, 1F);
        }
        return hit;
    }

    public int vortexLeft() {
        return vortexLeft;
    }

    public void startVortex() {
        ECSunkenDistrict.Config.Values cfg = ECSunkenDistrict.Config.values();
        vortexLeft = Math.max(1, cfg.vortexTicks());
        vortexClock = 0;
        anims.play(this, ANIM_VORTEX);
        playSound(ECSunkenDistrict.SOUND_TYRANT_VORTEX.get(), 2F, 1F);
        BossWarnings.attach(this, this, S2CBossWarningPacket.FX_VORTEX, position().add(0D, getBbHeight() * 0.5D, 0D), cfg.vortexRadius(), vortexLeft,
                VORTEX_COLOR);
    }

    public void tickVortex() {
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        ECSunkenDistrict.Config.Values cfg = ECSunkenDistrict.Config.values();
        if (vortexLeft > 0) {
            vortexLeft--;
            applyVortex(server, cfg);
            return;
        }
        if (cfg.vortexInterval() <= 0 || bossRoster().participants().isEmpty()) {
            vortexClock = 0;
            return;
        }
        if (++vortexClock >= cfg.vortexInterval()) {
            startVortex();
        }
    }

    public int applyVortex(ServerLevel server, ECSunkenDistrict.Config.Values cfg) {
        if (tickCount % 5 == 0) {
            server.sendParticles(ParticleTypes.BUBBLE, getX(), getY(0.5D), getZ(), 12, cfg.vortexRadius() * 0.4D, 0.8D, cfg.vortexRadius() * 0.4D, 0.1D);
        }
        int pulled = 0;
        for (ServerPlayer player : bossRoster().online()) {
            if (!vortexAffects(player, cfg.vortexRadius())) {
                continue;
            }
            pullTowards(player, cfg.vortexPull());
            drainAir(player);
            pulled++;
        }
        return pulled;
    }

    public boolean vortexAffects(ServerPlayer player, double radius) {
        return radius > 0D && isSkillTarget(player) && player.isInWater() && player.distanceToSqr(this) <= radius * radius;
    }

    private void pullTowards(ServerPlayer player, double speed) {
        if (!(speed > 0D)) {
            return;
        }
        Vec3 toward = position().add(0D, getBbHeight() * 0.5D, 0D).subtract(player.position());
        double length = toward.length();
        if (length < 1.0E-3D) {
            return;
        }
        player.setDeltaMovement(player.getDeltaMovement().add(toward.scale(speed / length)));
        player.hurtMarked = true;
    }

    public static boolean drainAir(ServerPlayer player) {
        if (!player.isEyeInFluid(FluidTags.WATER) || player.canBreatheUnderwater() || MobEffectUtil.hasWaterBreathing(player) || player.getAbilities().invulnerable) {
            return false;
        }
        int air = player.getAirSupply();
        if (air <= AIR_FLOOR) {
            return false;
        }
        int respiration = EnchantmentHelper.getRespiration(player);
        if (respiration > 0 && player.getRandom().nextInt(respiration + 1) > 0) {
            return false;
        }
        player.setAirSupply(air - 1);
        return true;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (altar != null) {
            tag.put(TAG_ALTAR, NbtUtils.writeBlockPos(altar));
        }
        if (home != null) {
            CompoundTag at = new CompoundTag();
            at.putDouble("x", home.x);
            at.putDouble("y", home.y);
            at.putDouble("z", home.z);
            tag.put(TAG_HOME, at);
        }
        tag.putInt(TAG_VORTEX_CLOCK, vortexClock);
        tag.putInt(TAG_VORTEX_LEFT, vortexLeft);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        altar = tag.contains(TAG_ALTAR, Tag.TAG_COMPOUND) ? NbtUtils.readBlockPos(tag.getCompound(TAG_ALTAR)) : null;
        if (tag.contains(TAG_HOME, Tag.TAG_COMPOUND)) {
            CompoundTag at = tag.getCompound(TAG_HOME);
            home = new Vec3(at.getDouble("x"), at.getDouble("y"), at.getDouble("z"));
        } else {
            home = null;
        }
        vortexClock = Math.max(0, tag.getInt(TAG_VORTEX_CLOCK));
        vortexLeft = Math.max(0, tag.getInt(TAG_VORTEX_LEFT));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ECSunkenDistrict.SOUND_TYRANT_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ECSunkenDistrict.SOUND_TYRANT_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ECSunkenDistrict.SOUND_TYRANT_DEATH.get();
    }

    @Override
    protected float getSoundVolume() {
        return 2F;
    }

    @Override
    public SoundSource getSoundSource() {
        return SoundSource.HOSTILE;
    }

    private final class BiteGoal extends MeleeAttackGoal {

        BiteGoal() {
            super(AbyssTyrantEntity.this, 1.2D, true);
        }

        @Override
        public boolean canUse() {
            return isInWater() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return isInWater() && super.canContinueToUse();
        }
    }

    public static double leashRange(double pullRange, double escapeRange) {
        double base = pullRange > 0D ? pullRange : escapeRange;
        return Math.max(MIN_LEASH, base - LEASH_MARGIN);
    }

    public boolean outsideLeash() {
        if (altar == null) {
            return false;
        }
        ECSunkenDistrict.Config.Values cfg = ECSunkenDistrict.Config.values();
        double leash = leashRange(cfg.pullRange(), cfg.escapeRange());
        return position().distanceToSqr(Vec3.atBottomCenterOf(altar.above())) > leash * leash;
    }

    // 只按出生点算的话，它常游到离祭坛 20 多格，追着它打的人一过拉回距离就被拽回穹顶
    private final class ReturnHomeGoal extends Goal {

        ReturnHomeGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (home == null || !isInWater()) {
                return false;
            }
            double toHome = distanceToSqr(home);
            return toHome > HOME_RANGE * HOME_RANGE || (toHome > 4D && outsideLeash());
        }

        @Override
        public boolean canContinueToUse() {
            return home != null && !getNavigation().isDone() && distanceToSqr(home) > 4D;
        }

        @Override
        public void start() {
            if (home != null) {
                getNavigation().moveTo(home.x, home.y, home.z, 1.4D);
            }
        }
    }
}
