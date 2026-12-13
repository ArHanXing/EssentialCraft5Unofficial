package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.entity.PoisonFumeEntity;
import com.flameforge.essentialcraft5.hoanna.HoannaHazards;
import com.flameforge.essentialcraft5.network.S2CBossFxPacket;
import com.flameforge.essentialcraft5.network.S2CBossWarningPacket;
import com.flameforge.essentialcraft5.registry.ECCalamityHeart;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECEffects;
import com.flameforge.essentialcraft5.registry.ECHoannaHazards;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// 只打名单里在线的参战者，不破坏、不放方块；有预警的招带 bypasses_armor、undodgeable，没有预警的暗袭、落石吃护甲
// 不存盘：读档后预警中的招都没了，毒雾、落石本来也不存盘
// 合相技、垂死反扑里过它身体的棱线和齐射不受 max_prisms 限制，次数由时机限住
public final class CalamityHeartSkills {

    public static final String KIND_FUME = "calamity_fume";
    public static final String KIND_ECHO_FUME = "calamity_echo_fume";
    public static final String KIND_RUBBLE = "calamity_rubble";
    public static final int BLACKOUT_COLOR = 0x14051E;
    public static final double PRISM_WIDTH = 1.5D;
    public static final double STRIKE_RADIUS = 1.8D;
    public static final double MARK_COLUMN = 8D;
    public static final double BREATH_COS = 0.766D;
    public static final double RING_SPEED = 0.6D;
    public static final double RING_BAND = 0.9D;
    public static final double RING_LAUNCH = 0.55D;
    public static final double REACH_SLACK = 8D;
    public static final int COMBO_LINES = 4;
    public static final int COMBO_FUMES = 3;
    public static final int COMBO_STRIKES = 4;
    public static final double BACKLASH_PUSH = 0.9D;
    public static final double BACKLASH_LIFT = 0.35D;
    public static final double BACKLASH_HEIGHT = 4D;
    // 预警圈仍用危险红，读招要紧
    public static final int BACKLASH_COLOR = 0xD0281E;
    public static final int CONVERGE_COLOR = 0xFFD27A;

    // 顺序要和 combo 的 pair 下标一致：蚀日、坠夜、瘴影、熔裂
    private static final CalamityHeartEntity.Aspect[][] COMBO_ASPECTS = {
            {CalamityHeartEntity.Aspect.SUN_ARRAY, CalamityHeartEntity.Aspect.FUMES},
            {CalamityHeartEntity.Aspect.DARKNESS, CalamityHeartEntity.Aspect.EARTHQUAKE},
            {CalamityHeartEntity.Aspect.DARKNESS, CalamityHeartEntity.Aspect.FUMES},
            {CalamityHeartEntity.Aspect.EARTHQUAKE, CalamityHeartEntity.Aspect.SUN_ARRAY},
    };

    public enum Kind {
        NORMAL, ECHO, SPECIAL
    }

    public enum Skill {
        PRISM(CalamityHeartEntity.Aspect.SUN_ARRAY, Kind.NORMAL),
        MARK(CalamityHeartEntity.Aspect.SUN_ARRAY, Kind.NORMAL),
        MIASMA(CalamityHeartEntity.Aspect.FUMES, Kind.NORMAL),
        BREATH(CalamityHeartEntity.Aspect.FUMES, Kind.NORMAL),
        BLACKOUT(CalamityHeartEntity.Aspect.DARKNESS, Kind.NORMAL),
        SHOCKWAVE(CalamityHeartEntity.Aspect.EARTHQUAKE, Kind.NORMAL),
        RUBBLE(CalamityHeartEntity.Aspect.EARTHQUAKE, Kind.NORMAL),
        NOON(CalamityHeartEntity.Aspect.SUN_ARRAY, Kind.ECHO),
        PERVADE(CalamityHeartEntity.Aspect.FUMES, Kind.ECHO),
        LONG_NIGHT(CalamityHeartEntity.Aspect.DARKNESS, Kind.ECHO),
        FAULT(CalamityHeartEntity.Aspect.EARTHQUAKE, Kind.ECHO),
        BACKLASH(null, Kind.SPECIAL),
        CONVERGE(null, Kind.SPECIAL),
        VOLLEY(null, Kind.SPECIAL);

        @Nullable
        private final CalamityHeartEntity.Aspect aspect;
        private final Kind kind;

        Skill(@Nullable CalamityHeartEntity.Aspect aspect, Kind kind) {
            this.aspect = aspect;
            this.kind = kind;
        }

        @Nullable
        public CalamityHeartEntity.Aspect aspect() {
            return aspect;
        }

        public boolean echo() {
            return kind == Kind.ECHO;
        }

        public Kind kind() {
            return kind;
        }

        public static Skill echoOf(CalamityHeartEntity.Aspect aspect) {
            return switch (aspect) {
                case SUN_ARRAY -> NOON;
                case FUMES -> PERVADE;
                case DARKNESS -> LONG_NIGHT;
                case EARTHQUAKE -> FAULT;
            };
        }
    }

    private final CalamityHeartEntity heart;
    private final List<Effect> effects = new ArrayList<>();
    private final Map<CalamityHeartEntity.Aspect, Integer> alternate = new EnumMap<>(CalamityHeartEntity.Aspect.class);
    private int rotation;
    private int cooldown;
    private int blackoutLeft = -1;
    private int blackoutWarn = -1;
    private int blackoutTotal;
    private int blackoutStrikes;
    private int strikesDone;
    private boolean blackoutFumes;
    private int crossTurn;

    CalamityHeartSkills(CalamityHeartEntity heart) {
        this.heart = heart;
    }

    private static ECCalamityHeart.Config.Skills s() {
        return ECCalamityHeart.Config.values().skills();
    }

    private static ECCalamityHeart.Config.Fury u() {
        return ECCalamityHeart.Config.values().fury();
    }

    public int cooldown() {
        return cooldown;
    }

    public int pending() {
        return effects.size();
    }

    public int pending(Skill skill) {
        int count = 0;
        for (Effect effect : effects) {
            if (effect.skill == skill) {
                count++;
            }
        }
        return count;
    }

    public boolean blackoutActive() {
        return blackoutLeft >= 0 || blackoutWarn >= 0;
    }

    public boolean converging() {
        return pending(Skill.CONVERGE) > 0;
    }

    public List<ServerPlayer> targets(double range) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer player : heart.bossRoster().online()) {
            if (heart.isSkillTarget(player) && player.distanceTo(heart) <= range) {
                out.add(player);
            }
        }
        return out;
    }

    private double reach() {
        return ECCalamityHeart.Config.values().fight().arenaRadius() + REACH_SLACK;
    }

    void tick(ServerLevel server) {
        tickEffects(server);
        if (heart.collapsing() || heart.dissipating()) {
            return;
        }
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        List<ServerPlayer> targets = targets(reach());
        List<CalamityHeartEntity.Aspect> aspects = heart.activeAspects();
        if (targets.isEmpty() || aspects.isEmpty()) {
            return;
        }
        for (int i = 0; i < aspects.size(); i++) {
            CalamityHeartEntity.Aspect aspect = aspects.get(Math.floorMod(rotation + i, aspects.size()));
            Skill skill = pick(aspect);
            if (skill != null) {
                rotation = Math.floorMod(rotation + i + 1, aspects.size());
                start(skill, targets.get(heart.getRandom().nextInt(targets.size())));
                return;
            }
        }
    }

    @Nullable
    private Skill pick(CalamityHeartEntity.Aspect aspect) {
        List<Skill> pool = new ArrayList<>(2);
        for (Skill skill : Skill.values()) {
            if (skill.aspect == aspect && skill.kind == Kind.NORMAL) {
                pool.add(skill);
            }
        }
        int start = alternate.getOrDefault(aspect, 0);
        for (int i = 0; i < pool.size(); i++) {
            Skill skill = pool.get(Math.floorMod(start + i, pool.size()));
            if (available(skill)) {
                alternate.put(aspect, Math.floorMod(start + i + 1, pool.size()));
                return skill;
            }
        }
        return null;
    }

    private boolean available(Skill skill) {
        ECCalamityHeart.Config.Skills k = s();
        return switch (skill) {
            case PRISM -> k.prismLines() > 0 && pending(Skill.PRISM) < k.maxPrisms();
            case MARK -> pending(Skill.MARK) == 0;
            case MIASMA -> k.fumesPerCast() > 0 && heart.skills().hasRoom(KIND_FUME, k.maxFumes());
            case BLACKOUT -> !blackoutActive();
            case SHOCKWAVE -> k.quakeRings() > 0;
            case RUBBLE -> k.rubbleCount() > 0 && heart.skills().hasRoom(KIND_RUBBLE, k.maxRubble());
            default -> true;
        };
    }

    // 遍历快照：结算时打死召唤者会在同一刻走契约失败 → 散去 → cancelAll 清空 effects，
    // 直接用迭代器会抛 ConcurrentModificationException，实体 tick 里抛出就是崩服；已经被清掉的招跳过
    public void tickEffects(ServerLevel server) {
        tickBlackout(server);
        if (effects.isEmpty()) {
            return;
        }
        for (Effect effect : List.copyOf(effects)) {
            if (!effects.contains(effect)) {
                continue;
            }
            if (effect.tick(server)) {
                effects.remove(effect);
            }
        }
    }

    public void start(Skill skill, ServerPlayer target) {
        if (!(heart.level() instanceof ServerLevel server)) {
            return;
        }
        cooldown = (int) Math.round(ECCalamityHeart.Config.values().fight().skillInterval() * heart.cooldownMultiplier());
        heart.getLookControl().setLookAt(target, 30F, 30F);
        ECCalamityHeart.Config.Skills k = s();
        switch (skill) {
            case PRISM -> prisms(server, k);
            case MARK -> {
                add(new Mark(target.getUUID(), k.markWarnTicks()));
                target.displayClientMessage(Component.translatable("message.essentialcraft5.calamity_heart.mark"), true);
                server.playSound(null, target.getX(), target.getY(), target.getZ(), ECCalamityHeart.SOUND_MARK.get(), SoundSource.HOSTILE, 1.5F, 1.2F);
            }
            case MIASMA -> fumes(server, KIND_FUME, k.maxFumes(), k.fumesPerCast(), k.fumeTicks());
            case BREATH -> {
                Vec3 dir = new Vec3(target.getX() - heart.getX(), 0D, target.getZ() - heart.getZ());
                add(new Breath(dir.lengthSqr() < 1.0E-6D ? new Vec3(1D, 0D, 0D) : dir.normalize(), k.breathWarnTicks()));
            }
            case BLACKOUT -> beginBlackout(k.blackoutWarnTicks(), k.blackoutTicks(), k.blackoutStrikes(), false);
            case SHOCKWAVE -> rings(k.quakeRings(), k.ringWarnTicks());
            case RUBBLE -> rubble(server, k);
            case NOON -> {
                add(new Noon(k.noonWarnTicks()));
                heart.tell("message.essentialcraft5.calamity_heart.echo.sun_array");
            }
            case PERVADE -> {
                fumes(server, KIND_ECHO_FUME, k.maxFumes(), k.maxFumes(), k.echoFumeTicks());
                heart.tell("message.essentialcraft5.calamity_heart.echo.fumes");
            }
            case LONG_NIGHT -> {
                beginBlackout(k.blackoutWarnTicks(), k.longNightTicks(), k.longNightStrikes(), false);
                heart.tell("message.essentialcraft5.calamity_heart.echo.darkness");
            }
            case FAULT -> {
                rings(k.faultRings(), k.ringWarnTicks());
                heart.tell("message.essentialcraft5.calamity_heart.echo.earthquake");
            }
            default -> {
            }
        }
        if (skill.echo()) {
            server.playSound(null, heart.getX(), heart.getY(), heart.getZ(), ECCalamityHeart.SOUND_ECHO.get(), SoundSource.HOSTILE, 3F, 1F);
        }
    }

    void echo(ServerLevel server, CalamityHeartEntity.Aspect aspect) {
        List<ServerPlayer> targets = targets(reach());
        if (!targets.isEmpty()) {
            start(Skill.echoOf(aspect), targets.get(heart.getRandom().nextInt(targets.size())));
        }
    }

    public void cancelCast() {
        effects.clear();
        BossWarnings.cancel(heart);
    }

    public void cancelAll(ServerLevel server) {
        effects.clear();
        BossWarnings.cancel(heart);
        if (blackoutActive()) {
            endBlackout();
        }
    }

    private void add(Effect effect) {
        effects.add(effect);
        effect.announce();
    }

    private void prisms(ServerLevel server, ECCalamityHeart.Config.Skills k) {
        prismsThroughTargets(server, Math.min(k.prismLines(), Math.max(0, k.maxPrisms() - pending(Skill.PRISM))));
    }

    private void prismsThroughTargets(ServerLevel server, int count) {
        Vec3 center = heart.arenaCenter();
        double radius = ECCalamityHeart.Config.values().fight().arenaRadius();
        List<ServerPlayer> targets = targets(reach());
        for (int i = 0; i < count; i++) {
            Vec3 through = targets.isEmpty() ? center : targets.get(heart.getRandom().nextInt(targets.size())).position();
            double angle = heart.getRandom().nextDouble() * Math.PI;
            Vec3 dir = new Vec3(Math.cos(angle), 0D, Math.sin(angle));
            add(new Prism(new Vec3(through.x, heart.floorTop(), through.z), dir, radius, s().prismWarnTicks()));
        }
        server.playSound(null, heart.getX(), heart.getY(), heart.getZ(), ECCalamityHeart.SOUND_PRISM.get(), SoundSource.HOSTILE, 1.5F, 1.4F);
    }

    private void cross(ServerLevel server, int lines) {
        if (lines <= 0) {
            return;
        }
        double radius = ECCalamityHeart.Config.values().fight().arenaRadius();
        Vec3 through = new Vec3(heart.getX(), heart.floorTop(), heart.getZ());
        double base = (crossTurn++ & 7) * Math.PI / 8D;
        for (int i = 0; i < lines; i++) {
            double angle = base + Math.PI * i / lines;
            add(new Prism(through, new Vec3(Math.cos(angle), 0D, Math.sin(angle)), radius, s().prismWarnTicks()));
        }
        server.playSound(null, heart.getX(), heart.getY(), heart.getZ(), ECCalamityHeart.SOUND_PRISM.get(), SoundSource.HOSTILE, 2F, 1.1F);
    }

    public static boolean onPrism(Vec3 through, Vec3 dir, Vec3 center, double radius, Vec3 at) {
        double px = at.x - through.x;
        double pz = at.z - through.z;
        double cross = Math.abs(px * dir.z - pz * dir.x);
        return cross <= PRISM_WIDTH && Math.hypot(at.x - center.x, at.z - center.z) <= radius + PRISM_WIDTH;
    }

    public int fumes(ServerLevel server, String kind, int max, int count, int lifetime) {
        List<ServerPlayer> targets = targets(reach());
        if (targets.isEmpty()) {
            return 0;
        }
        int placed = 0;
        for (int i = 0; i < count && heart.skills().hasRoom(kind, max); i++) {
            ServerPlayer near = targets.get(heart.getRandom().nextInt(targets.size()));
            double angle = heart.getRandom().nextDouble() * Math.PI * 2D;
            double distance = 3D + heart.getRandom().nextDouble() * 3D;
            PoisonFumeEntity fume = ECHoannaHazards.POISON_FUME.get().create(server);
            if (fume == null) {
                break;
            }
            fume.moveTo(near.getX() + Math.cos(angle) * distance, near.getY() + 1D, near.getZ() + Math.sin(angle) * distance, 0F, 0F);
            fume.bindBoss(heart, lifetime);
            if (server.addFreshEntity(fume) && !fume.isRemoved()) {
                heart.skills().track(kind, fume);
                placed++;
            }
        }
        return placed;
    }

    public boolean fumeAt(ServerLevel server, Vec3 at, String kind, int max, int lifetime) {
        if (!heart.skills().hasRoom(kind, max)) {
            return false;
        }
        PoisonFumeEntity fume = ECHoannaHazards.POISON_FUME.get().create(server);
        if (fume == null) {
            return false;
        }
        fume.moveTo(at.x, at.y + 1D, at.z, 0F, 0F);
        fume.bindBoss(heart, lifetime);
        if (server.addFreshEntity(fume) && !fume.isRemoved()) {
            heart.skills().track(kind, fume);
            return true;
        }
        return false;
    }

    private void beginBlackout(int warn, int length, int strikes, boolean fumes) {
        if (blackoutLeft >= 0) {
            blackoutLeft = Math.max(blackoutLeft, length);
            blackoutTotal = Math.max(blackoutTotal, length);
            blackoutStrikes += strikes;
            blackoutFumes |= fumes;
            return;
        }
        blackoutWarn = Math.max(1, warn);
        blackoutTotal = Math.max(1, length);
        blackoutStrikes = Math.max(0, strikes);
        blackoutFumes = fumes;
        strikesDone = 0;
        heart.tell("message.essentialcraft5.calamity_heart.blackout_warning");
    }

    private void tickBlackout(ServerLevel server) {
        if (blackoutWarn >= 0) {
            if (heart.tickCount % 3 == 0) {
                server.sendParticles(ParticleTypes.SQUID_INK, heart.getX(), heart.getY() + 1.5D, heart.getZ(), 6, 1D, 1D, 1D, 0.02D);
            }
            if (--blackoutWarn < 0) {
                blackoutLeft = blackoutTotal;
                heart.setBlackout(true);
                S2CBossFxPacket.send(heart.bossRoster().online(), S2CBossFxPacket.of(S2CBossFxPacket.BLACKOUT, heart, 1F, (float) BLACKOUT_COLOR));
                server.playSound(null, heart.getX(), heart.getY(), heart.getZ(), ECCalamityHeart.SOUND_BLACKOUT.get(), SoundSource.HOSTILE, 2F, 0.6F);
                heart.tell("message.essentialcraft5.calamity_heart.blackout");
            }
            return;
        }
        if (blackoutLeft < 0) {
            return;
        }
        int elapsed = blackoutTotal - blackoutLeft;
        if (strikesDone < blackoutStrikes && elapsed >= (long) blackoutTotal * (strikesDone + 1) / (blackoutStrikes + 1)) {
            strikesDone++;
            List<ServerPlayer> targets = targets(reach());
            if (!targets.isEmpty()) {
                ServerPlayer target = targets.get(heart.getRandom().nextInt(targets.size()));
                add(new Strike(target.getUUID(), target.position(), heart.position().add(0D, heart.getBbHeight() * 0.5D, 0D),
                        s().strikeWarnTicks(), blackoutFumes));
            }
        }
        if (--blackoutLeft < 0) {
            endBlackout();
        }
    }

    private void endBlackout() {
        blackoutLeft = -1;
        blackoutWarn = -1;
        blackoutFumes = false;
        heart.setBlackout(false);
        S2CBossFxPacket.send(heart.bossRoster().online(), S2CBossFxPacket.of(S2CBossFxPacket.BLACKOUT, heart, 0F, (float) BLACKOUT_COLOR));
    }

    private void rings(int count, int warn) {
        Vec3 origin = new Vec3(heart.getX(), heart.floorTop(), heart.getZ());
        for (int i = 0; i < count; i++) {
            add(new Ring(origin, Math.max(1, warn) * (i + 1)));
        }
    }

    private void rubble(ServerLevel server, ECCalamityHeart.Config.Skills k) {
        rubble(server, k, k.rubbleCount());
    }

    private void rubble(ServerLevel server, ECCalamityHeart.Config.Skills k, int count) {
        List<ServerPlayer> targets = targets(reach());
        if (targets.isEmpty()) {
            return;
        }
        for (int i = 0; i < count && heart.skills().hasRoom(KIND_RUBBLE, k.maxRubble()); i++) {
            ServerPlayer near = targets.get(heart.getRandom().nextInt(targets.size()));
            double ox = i == 0 ? 0D : (heart.getRandom().nextDouble() * 2D - 1D) * 2.5D;
            double oz = i == 0 ? 0D : (heart.getRandom().nextDouble() * 2D - 1D) * 2.5D;
            CalamityRubbleEntity rock = ECCalamityHeart.CALAMITY_RUBBLE.get().create(server);
            if (rock == null) {
                break;
            }
            rock.bind(heart, new Vec3(near.getX() + ox, near.getY(), near.getZ() + oz), k.rubbleWarnTicks());
            if (server.addFreshEntity(rock) && !rock.isRemoved()) {
                heart.skills().track(KIND_RUBBLE, rock);
                rock.announce();
            }
        }
    }

    public boolean backlash(ServerLevel server, Vec3 base) {
        ECCalamityHeart.Config.Fury u = u();
        if (!(u.backlashDamage() > 0D) && !(u.backlashPercent() > 0D)) {
            return false;
        }
        add(new Backlash(base, u.backlashRadius(), u.backlashWarnTicks()));
        server.playSound(null, base.x, base.y, base.z, ECCalamityHeart.SOUND_PULSE.get(), SoundSource.HOSTILE, 2F, 1.4F);
        return true;
    }

    public boolean converge(ServerLevel server) {
        ECCalamityHeart.Config.Fury u = u();
        if (!(u.convergeDamage() > 0D) && !(u.convergePercent() > 0D)) {
            return false;
        }
        add(new Converge(new Vec3(heart.getX(), heart.floorTop(), heart.getZ()), u.convergeRadius(), u.convergeWarnTicks()));
        server.playSound(null, heart.getX(), heart.getY(), heart.getZ(), ECCalamityHeart.SOUND_ECHO.get(), SoundSource.HOSTILE, 3F, 0.6F);
        return true;
    }

    // 放完把冷却顶到至少一个间隔，免得紧接着再来一招
    public void combo(ServerLevel server, int pair) {
        ECCalamityHeart.Config.Skills k = s();
        int which = Math.floorMod(pair, 4);
        CalamityHeartEntity.Aspect[] two = COMBO_ASPECTS[which];
        double lift = heart.getY() + heart.getBbHeight() * 0.5D - heart.floorTop();
        BossWarnings.resolve(heart, S2CBossWarningPacket.FX_COMBO, heart.position().add(0D, heart.getBbHeight() * 0.5D, 0D), heart.getBbWidth() * 0.5D,
                0D, new Vec3(0D, lift, 0D), 0, two[0].color(), two[1].color());
        switch (which) {
            case 0 -> {
                cross(server, COMBO_LINES);
                fumes(server, KIND_FUME, k.maxFumes(), COMBO_FUMES, k.fumeTicks());
            }
            case 1 -> {
                int warn = Math.max(1, k.blackoutWarnTicks());
                int length = Math.max(1, k.blackoutTicks());
                beginBlackout(warn, length, 0, false);
                add(new Volley(warn + length / 3, k.rubbleCount()));
                add(new Volley(warn + length * 2 / 3, k.rubbleCount()));
            }
            case 2 -> beginBlackout(k.blackoutWarnTicks(), k.blackoutTicks(), COMBO_STRIKES, true);
            default -> {
                rings(k.quakeRings(), k.ringWarnTicks());
                cross(server, COMBO_LINES);
            }
        }
        server.playSound(null, heart.getX(), heart.getY(), heart.getZ(), ECCalamityHeart.SOUND_ECHO.get(), SoundSource.HOSTILE, 3F, 1.2F);
        int interval = (int) Math.round(ECCalamityHeart.Config.values().fight().skillInterval() * heart.cooldownMultiplier());
        cooldown = Math.max(cooldown, interval);
    }

    public void deathThroe(ServerLevel server, int n) {
        double lift = heart.getY() + heart.getBbHeight() * 0.5D - heart.floorTop();
        BossWarnings.resolve(heart, S2CBossWarningPacket.FX_THROE, heart.position().add(0D, heart.getBbHeight() * 0.5D, 0D),
                Math.min(12D, ECCalamityHeart.Config.values().fight().arenaRadius()), 0D, new Vec3(0D, lift, 0D), 0,
                CalamityHeartEntity.COLLAPSE_COLOR, 0);
        if ((n & 1) == 0) {
            rings(s().faultRings(), s().ringWarnTicks());
            server.playSound(null, heart.getX(), heart.getY(), heart.getZ(), ECCalamityHeart.SOUND_QUAKE.get(), SoundSource.HOSTILE, 2.5F, 0.5F);
        } else {
            prismsThroughTargets(server, Math.max(0, u().volleyLines()));
        }
    }

    public static boolean hit(LivingEntity target, DamageSource source, double flat, double percent) {
        float amount = MatrixShadeSkills.damageFor(target, flat, percent);
        if (!(amount > 0F)) {
            return false;
        }
        target.invulnerableTime = 0;
        return target.hurt(source, amount);
    }

    static void ring(ServerLevel server, Vec3 center, double radius, ParticleOptions particle, int points) {
        MatrixShadeSkills.ring(server, center, radius, particle, points);
    }

    private abstract class Effect {
        final Skill skill;
        int ticks;

        Effect(Skill skill, int ticks) {
            this.skill = skill;
            this.ticks = Math.max(1, ticks);
        }

        boolean tick(ServerLevel server) {
            warn(server);
            if (--ticks > 0) {
                return false;
            }
            resolve(server);
            return true;
        }

        void announce() {
        }

        void warn(ServerLevel server) {
        }

        abstract void resolve(ServerLevel server);
    }

    private final class Prism extends Effect {
        final Vec3 through;
        final Vec3 dir;
        final double radius;

        Prism(Vec3 through, Vec3 dir, double radius, int ticks) {
            super(Skill.PRISM, ticks);
            this.through = through;
            this.dir = dir;
            this.radius = radius;
        }

        @Override
        void announce() {
            BossWarnings.line(heart, through.subtract(dir.scale(radius)), through.add(dir.scale(radius)), PRISM_WIDTH, ticks, BossWarnings.SOLAR);
        }

        @Override
        void resolve(ServerLevel server) {
            Vec3 center = heart.arenaCenter();
            BossWarnings.resolve(heart, S2CBossWarningPacket.FX_PRISM, through, radius, PRISM_WIDTH, dir.scale(radius), 0, BossWarnings.SOLAR, 0);
            ECCalamityHeart.Config.Skills k = s();
            for (ServerPlayer player : targets(Double.MAX_VALUE)) {
                if (onPrism(through, dir, center, radius, player.position())
                        && hit(player, ECDamageTypes.calamitySolar(heart), k.prismDamage(), k.prismPercent()) && k.prismFireSeconds() > 0) {
                    player.setSecondsOnFire(k.prismFireSeconds());
                }
            }
        }
    }

    private final class Mark extends Effect {
        final UUID target;

        Mark(UUID target, int ticks) {
            super(Skill.MARK, ticks);
            this.target = target;
        }

        @Override
        void announce() {
            if (heart.level() instanceof ServerLevel server) {
                ServerPlayer player = ECProtection.onlinePlayer(server.getServer(), target);
                if (player != null && player.level() == server) {
                    BossWarnings.column(heart, player, player.position(), MARK_COLUMN, 1D, ticks, BossWarnings.SOLAR);
                }
            }
        }

        @Override
        void resolve(ServerLevel server) {
            ServerPlayer player = ECProtection.onlinePlayer(server.getServer(), target);
            if (player == null || !heart.isSkillTarget(player)) {
                return;
            }
            server.playSound(null, player.getX(), player.getY(), player.getZ(), ECCalamityHeart.SOUND_MARK.get(), SoundSource.HOSTILE, 2F, 0.6F);
            boolean exposed = HoannaHazards.exposedToSky(server, player);
            BossWarnings.resolve(heart, S2CBossWarningPacket.FX_SUNFALL, player.position(), MARK_COLUMN, exposed ? 1D : 0D, Vec3.ZERO, 0,
                    BossWarnings.SOLAR, 0);
            if (exposed) {
                hit(player, ECDamageTypes.calamitySolar(heart), 0D, s().markPercent());
            }
        }
    }

    private final class Noon extends Effect {
        Noon(int ticks) {
            super(Skill.NOON, ticks);
        }

        @Override
        void announce() {
            BossWarnings.circle(heart, null, heart.arenaCenter(), Math.min(12D, ECCalamityHeart.Config.values().fight().arenaRadius()), ticks,
                    BossWarnings.SOLAR);
        }

        @Override
        void resolve(ServerLevel server) {
            BossWarnings.resolve(heart, S2CBossWarningPacket.FX_NOON, heart.arenaCenter(), Math.min(12D, ECCalamityHeart.Config.values().fight().arenaRadius()),
                    BossWarnings.SOLAR);
            for (ServerPlayer player : targets(Double.MAX_VALUE)) {
                if (HoannaHazards.exposedToSky(server, player)) {
                    hit(player, ECDamageTypes.calamitySolar(heart), 0D, s().noonPercent());
                }
            }
        }
    }

    private final class Breath extends Effect {
        final Vec3 dir;

        Breath(Vec3 dir, int ticks) {
            super(Skill.BREATH, ticks);
            this.dir = dir;
        }

        @Override
        void announce() {
            BossWarnings.sector(heart, heart, new Vec3(heart.getX(), heart.floorTop(), heart.getZ()), s().breathRange(), dir, Math.acos(BREATH_COS),
                    ticks, BossWarnings.CORROSION);
        }

        @Override
        void resolve(ServerLevel server) {
            ECCalamityHeart.Config.Skills k = s();
            server.playSound(null, heart.getX(), heart.getY(), heart.getZ(), ECCalamityHeart.SOUND_BREATH.get(), SoundSource.HOSTILE, 2F, 0.7F);
            for (ServerPlayer player : targets(Double.MAX_VALUE)) {
                if (inBreath(player.position(), k.breathRange()) && hit(player, ECDamageTypes.calamity(heart), k.breathDamage(), k.breathPercent())
                        && k.corrosionTicks() > 0) {
                    player.addEffect(new MobEffectInstance(ECEffects.CORROSION.get(), k.corrosionTicks(), 0), heart);
                }
            }
        }

        boolean inBreath(Vec3 at, double range) {
            Vec3 to = new Vec3(at.x - heart.getX(), 0D, at.z - heart.getZ());
            double distance = to.length();
            if (distance > range || Math.abs(at.y - heart.floorTop()) > 10D) {
                return false;
            }
            return distance < 1.0E-3D || to.scale(1D / distance).dot(dir) >= BREATH_COS;
        }
    }

    private final class Strike extends Effect {
        final UUID target;
        final Vec3 aim;
        final Vec3 from;
        final boolean fume;

        Strike(UUID target, Vec3 aim, Vec3 from, int ticks, boolean fume) {
            super(Skill.BLACKOUT, ticks);
            this.target = target;
            this.aim = aim;
            this.from = from;
            this.fume = fume;
        }

        final Set<UUID> told = new HashSet<>();

        @Override
        void announce() {
            warn(null);
        }

        @Override
        void warn(@Nullable ServerLevel server) {
            if (server != null && ticks % 2 != 0) {
                return;
            }
            List<ServerPlayer> viewers = new ArrayList<>();
            for (ServerPlayer viewer : targets(Double.MAX_VALUE)) {
                if (CalamityHeartEntity.holdsLight(viewer) && told.add(viewer.getUUID())) {
                    viewers.add(viewer);
                }
            }
            if (!viewers.isEmpty()) {
                BossWarnings.tether(heart, from, aim.add(0D, 1D, 0D), ticks, BossWarnings.SHADOW, viewers);
                BossWarnings.circleFor(heart, aim, STRIKE_RADIUS, ticks, BossWarnings.SHADOW, viewers);
            }
        }

        @Override
        void resolve(ServerLevel server) {
            BossWarnings.resolve(heart, S2CBossWarningPacket.FX_STRIKE, aim, STRIKE_RADIUS, 0D, from.subtract(aim), 0, BossWarnings.SHADOW, 0);
            if (fume) {
                fumeAt(server, aim, KIND_FUME, s().maxFumes(), s().fumeTicks());
            }
            ServerPlayer player = ECProtection.onlinePlayer(server.getServer(), target);
            if (player == null || !heart.isSkillTarget(player)) {
                return;
            }
            if (Math.hypot(player.getX() - aim.x, player.getZ() - aim.z) <= STRIKE_RADIUS && Math.abs(player.getY() - aim.y) <= 3D) {
                double damage = s().strikeDamage();
                player.invulnerableTime = 0;
                if (damage > 0D && player.hurt(heart.damageSources().mobAttack(heart), (float) damage)) {
                    server.playSound(null, player.getX(), player.getY(), player.getZ(), ECCalamityHeart.SOUND_STRIKE.get(), SoundSource.HOSTILE, 1.5F, 0.8F);
                }
            }
        }
    }

    private final class Ring extends Effect {
        final Vec3 origin;
        final Set<UUID> struck = new HashSet<>();
        double radius;
        int delay;

        Ring(Vec3 origin, int delay) {
            super(Skill.SHOCKWAVE, 1);
            this.origin = origin;
            this.delay = delay;
        }

        @Override
        void announce() {
            BossWarnings.ring(heart, null, origin, 0D, ECCalamityHeart.Config.values().fight().arenaRadius() + REACH_SLACK, RING_SPEED, RING_BAND,
                    delay, BossWarnings.QUAKE);
        }

        @Override
        boolean tick(ServerLevel server) {
            if (delay > 0) {
                if (--delay == 0) {
                    server.playSound(null, origin.x, origin.y, origin.z, ECCalamityHeart.SOUND_QUAKE.get(), SoundSource.HOSTILE, 2F, 0.6F);
                }
                return false;
            }
            radius += RING_SPEED;
            ECCalamityHeart.Config.Skills k = s();
            for (ServerPlayer player : targets(Double.MAX_VALUE)) {
                if (struck.contains(player.getUUID()) || !player.onGround() || Math.abs(player.getY() - origin.y) > 3D) {
                    continue;
                }
                double distance = Math.hypot(player.getX() - origin.x, player.getZ() - origin.z);
                if (Math.abs(distance - radius) <= RING_BAND) {
                    struck.add(player.getUUID());
                    if (hit(player, ECDamageTypes.calamity(heart), k.quakeDamage(), k.quakePercent())) {
                        player.push(0D, RING_LAUNCH, 0D);
                        player.hurtMarked = true;
                    }
                }
            }
            return radius > ECCalamityHeart.Config.values().fight().arenaRadius() + REACH_SLACK;
        }

        @Override
        void resolve(ServerLevel server) {
        }
    }

    private final class Volley extends Effect {
        final int count;

        Volley(int ticks, int count) {
            super(Skill.VOLLEY, ticks);
            this.count = count;
        }

        @Override
        void resolve(ServerLevel server) {
            rubble(server, s(), count);
        }
    }

    private final class Backlash extends Effect {
        final Vec3 base;
        final double radius;

        Backlash(Vec3 base, double radius, int ticks) {
            super(Skill.BACKLASH, ticks);
            this.base = base;
            this.radius = radius;
        }

        @Override
        void announce() {
            BossWarnings.pillarCircle(heart, base, radius, ECCalamityHeart.CALAMITY_PILLAR.get().getHeight(), ticks, BossWarnings.DANGER);
        }

        @Override
        void resolve(ServerLevel server) {
            ECCalamityHeart.Config.Fury u = u();
            BossWarnings.resolve(heart, S2CBossWarningPacket.FX_BACKLASH, base, radius, ECCalamityHeart.CALAMITY_PILLAR.get().getHeight(), Vec3.ZERO, 0,
                    BACKLASH_COLOR, 0);
            server.playSound(null, base.x, base.y, base.z, ECCalamityHeart.SOUND_PILLAR_BREAK.get(), SoundSource.HOSTILE, 2.5F, 1.3F);
            for (ServerPlayer player : targets(Double.MAX_VALUE)) {
                double dx = player.getX() - base.x;
                double dz = player.getZ() - base.z;
                double distance = Math.hypot(dx, dz);
                if (distance > radius || Math.abs(player.getY() - base.y) > BACKLASH_HEIGHT) {
                    continue;
                }
                if (hit(player, ECDamageTypes.calamity(heart), u.backlashDamage(), u.backlashPercent())) {
                    Vec3 away = distance < 1.0E-3D ? new Vec3(1D, 0D, 0D) : new Vec3(dx / distance, 0D, dz / distance);
                    player.push(away.x * BACKLASH_PUSH, BACKLASH_LIFT, away.z * BACKLASH_PUSH);
                    player.hurtMarked = true;
                }
            }
        }
    }

    private final class Converge extends Effect {
        final Vec3 origin;
        final double radius;
        final int total;

        Converge(Vec3 origin, double radius, int ticks) {
            super(Skill.CONVERGE, ticks);
            this.origin = origin;
            this.radius = radius;
            this.total = Math.max(1, ticks);
        }

        @Override
        void announce() {
            double arena = Math.max(radius, ECCalamityHeart.Config.values().fight().arenaRadius());
            BossWarnings.safeZone(heart, origin, radius, arena, total, CONVERGE_COLOR, BossWarnings.DANGER);
        }

        @Override
        void resolve(ServerLevel server) {
            ECCalamityHeart.Config.Fury u = u();
            server.playSound(null, origin.x, origin.y, origin.z, ECCalamityHeart.SOUND_COLLAPSE.get(), SoundSource.HOSTILE, 3F, 1.2F);
            double arena = Math.max(radius, ECCalamityHeart.Config.values().fight().arenaRadius());
            BossWarnings.resolve(heart, S2CBossWarningPacket.FX_CONVERGE, origin, radius, arena, Vec3.ZERO, 0, CONVERGE_COLOR, heart.mainAspect().color());
            for (ServerPlayer player : targets(Double.MAX_VALUE)) {
                if (Math.hypot(player.getX() - origin.x, player.getZ() - origin.z) > radius) {
                    hit(player, ECDamageTypes.calamity(heart), u.convergeDamage(), u.convergePercent());
                }
            }
            heart.shake(CalamityHeartEntity.SHAKE_MEDIUM, CalamityHeartEntity.SHAKE_TICKS);
        }
    }

    public double ringRadius(int n) {
        int i = 0;
        for (Effect effect : effects) {
            if (effect instanceof Ring ring && i++ == n) {
                return ring.delay > 0 ? -ring.delay : ring.radius;
            }
        }
        return Double.NaN;
    }
}
