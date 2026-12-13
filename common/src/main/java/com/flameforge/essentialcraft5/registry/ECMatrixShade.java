package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.entity.boss.MatrixShadeEntity;
import com.flameforge.essentialcraft5.entity.boss.MatrixShadeMirror;
import com.flameforge.essentialcraft5.entity.boss.MatrixShadePillar;
import com.flameforge.essentialcraft5.entity.boss.MatrixShadeSpike;
import com.flameforge.essentialcraft5.item.MatrixConduitItem;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 召唤在 entity/boss/MatrixShadeSummon，退还在 MatrixShadeContracts（SavedData），招式在 MatrixShadeSkills
public final class ECMatrixShade {

    public static final DeferredHolder<EntityType<?>, EntityType<MatrixShadeEntity>> MATRIX_SHADE = ECEntities.register("matrix_shade",
            EntityType.Builder.<MatrixShadeEntity>of(MatrixShadeEntity::new, MobCategory.MONSTER)
                    .sized(MatrixShadeEntity.WIDTH, MatrixShadeEntity.HEIGHT).fireImmune().clientTrackingRange(10).updateInterval(2));

    public static final DeferredHolder<EntityType<?>, EntityType<MatrixShadeMirror>> SHADE_MIRROR = ECEntities.register("shade_mirror",
            EntityType.Builder.<MatrixShadeMirror>of(MatrixShadeMirror::new, MobCategory.MISC)
                    .sized(MatrixShadeEntity.WIDTH, MatrixShadeEntity.HEIGHT).fireImmune().clientTrackingRange(10).updateInterval(2));

    public static final DeferredHolder<EntityType<?>, EntityType<MatrixShadeSpike>> MIND_SPIKE = ECEntities.register("mind_spike",
            EntityType.Builder.<MatrixShadeSpike>of(MatrixShadeSpike::new, MobCategory.MISC)
                    .sized(0.8F, 1.6F).fireImmune().clientTrackingRange(10).updateInterval(4));

    public static final DeferredHolder<EntityType<?>, EntityType<MatrixShadePillar>> DISORDER_PILLAR = ECEntities.register("disorder_pillar",
            EntityType.Builder.<MatrixShadePillar>of(MatrixShadePillar::new, MobCategory.MISC)
                    .sized(MatrixShadePillar.RADIUS * 2F, 3F).fireImmune().noSummon().clientTrackingRange(8).updateInterval(20));

    public static final DeferredItem<ECEntities.SpawnEgg> MATRIX_SHADE_SPAWN_EGG =
            ECEntities.spawnEgg("matrix_shade_spawn_egg", MATRIX_SHADE, 0x1A1026, 0xD040C0);

    public static final DeferredItem<MatrixConduitItem> MATRIX_CONDUIT = ECItems.register("matrix_conduit",
            () -> new MatrixConduitItem(new Item.Properties().stacksTo(16).rarity(Rarity.RARE)), ItemSpec.generated("item/matrix_conduit"));

    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SUMMON = ECSounds.register("sound.mob.matrix_shade.summon");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_AMBIENT = ECSounds.register("sound.mob.matrix_shade.ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_HURT = ECSounds.register("sound.mob.matrix_shade.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_DEATH = ECSounds.register("sound.mob.matrix_shade.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_PHASE = ECSounds.register("sound.mob.matrix_shade.phase");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_GRIP = ECSounds.register("sound.mob.matrix_shade.grip");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SLAM = ECSounds.register("sound.mob.matrix_shade.slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_MIRROR = ECSounds.register("sound.mob.matrix_shade.mirror");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_MIRROR_BREAK = ECSounds.register("sound.mob.matrix_shade.mirror_break");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SPIKE = ECSounds.register("sound.mob.matrix_shade.spike");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_WHISPER = ECSounds.register("sound.mob.matrix_shade.whisper");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_ARC = ECSounds.register("sound.mob.matrix_shade.arc");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_PILLAR = ECSounds.register("sound.mob.matrix_shade.pillar");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_CONVERGE = ECSounds.register("sound.mob.matrix_shade.converge");

    private ECMatrixShade() {
    }

    public static void init() {
        ECConfig.general(Config::define);
        ECEntities.attributes(MATRIX_SHADE, MatrixShadeEntity::createAttributes);
        ECEntities.attributes(SHADE_MIRROR, MatrixShadeMirror::createAttributes);
        ECEntities.attributes(MIND_SPIKE, MatrixShadeSpike::createAttributes);
    }

    // 设计稿没给的几种招式伤害、上限是这里定的，写在 DEFAULTS 的注释里
    public static final class Config {

        // espePerDamage 按治腐化的折法：默认 0.5 有效约合 1.39 原始、3 档约 0.69；不收 MRU
        public record Summon(int minDamage, int maxAbsorbed, double espePerDamage, int exclusiveRadius, int crystalStep,
                             int summonerAwayTicks, int dissipateTicks) {
        }

        public record Fight(double baseHealth, int absorbedPerHealth, double armor, double toughness, double attackDamage,
                            double perHit, double perSecond, double arenaRadius, double pullRange, double escapeRange,
                            int phaseShiftTicks, int enrageTicks, double enrageCooldown, int skillInterval, int experience) {
        }

        // 有预警的大招按固定值加目标最大生命的比例算：能躲的才穿甲
        public record Skills(double slamDamage, double slamPercent, double pillarDamage, double pillarPercent,
                             double arcDamage, double arcPercent, double arcChainRange, int arcMaxTargets,
                             double convergeDamage, double convergePercent, double whisperDamage, double whisperPercent,
                             int gripTicks, double spikeDamageTaken, int maxMirrors, int maxSpikes, int maxPillars) {
        }

        public record Values(Summon summon, Fight fight, Skills skills) {
        }

        // 双拳 9 同原版铁傀儡一档；电弧每跳、收束、低语、握、心智钉、镜影、失序之柱上限和两招间隔是这里定的，其余照设计稿
        public static final Values DEFAULTS = new Values(
                new Summon(18_000, 72_000, 0.5D, 128, 24_000, 600, 200),
                new Fight(300D, 600, 8D, 4D, 9D, 25D, 15D, 20D, 24D, 48D, 40, 6_000, 0.7D, 50, 100),
                new Skills(10D, 0.10D, 8D, 0.12D, 4D, 0.06D, 10D, 4, 6D, 0.08D, 6D, 0.08D, 80, 0.5D, 3, 2, 4));

        private static ModConfigSpec.IntValue minDamage;
        private static ModConfigSpec.IntValue maxAbsorbed;
        private static ModConfigSpec.DoubleValue espePerDamage;
        private static ModConfigSpec.IntValue exclusiveRadius;
        private static ModConfigSpec.IntValue crystalStep;
        private static ModConfigSpec.IntValue summonerAwayTicks;
        private static ModConfigSpec.IntValue dissipateTicks;

        private static ModConfigSpec.DoubleValue baseHealth;
        private static ModConfigSpec.IntValue absorbedPerHealth;
        private static ModConfigSpec.DoubleValue armor;
        private static ModConfigSpec.DoubleValue toughness;
        private static ModConfigSpec.DoubleValue attackDamage;
        private static ModConfigSpec.DoubleValue perHit;
        private static ModConfigSpec.DoubleValue perSecond;
        private static ModConfigSpec.DoubleValue arenaRadius;
        private static ModConfigSpec.DoubleValue pullRange;
        private static ModConfigSpec.DoubleValue escapeRange;
        private static ModConfigSpec.IntValue phaseShiftTicks;
        private static ModConfigSpec.IntValue enrageTicks;
        private static ModConfigSpec.DoubleValue enrageCooldown;
        private static ModConfigSpec.IntValue skillInterval;
        private static ModConfigSpec.IntValue experience;

        private static ModConfigSpec.DoubleValue slamDamage;
        private static ModConfigSpec.DoubleValue slamPercent;
        private static ModConfigSpec.DoubleValue pillarDamage;
        private static ModConfigSpec.DoubleValue pillarPercent;
        private static ModConfigSpec.DoubleValue arcDamage;
        private static ModConfigSpec.DoubleValue arcPercent;
        private static ModConfigSpec.DoubleValue arcChainRange;
        private static ModConfigSpec.IntValue arcMaxTargets;
        private static ModConfigSpec.DoubleValue convergeDamage;
        private static ModConfigSpec.DoubleValue convergePercent;
        private static ModConfigSpec.DoubleValue whisperDamage;
        private static ModConfigSpec.DoubleValue whisperPercent;
        private static ModConfigSpec.IntValue gripTicks;
        private static ModConfigSpec.DoubleValue spikeDamageTaken;
        private static ModConfigSpec.IntValue maxMirrors;
        private static ModConfigSpec.IntValue maxSpikes;
        private static ModConfigSpec.IntValue maxPillars;

        @Nullable
        private static volatile Values testOverride;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            Summon s = DEFAULTS.summon();
            Fight f = DEFAULTS.fight();
            Skills k = DEFAULTS.skills();
            builder.comment("Matrix Specter: the optional boss summoned with a Matrix Conduit on a Soul Pentacle.",
                            "矩阵之影：拿矩阵导流符在灵魂五芒星上召出来的可选首领")
                    .push(List.of(ECMobFramework.CONFIG_SECTION, "matrix_shade"));

            minDamage = builder.comment("The summoner needs at least this much matrix damage.", "召唤者的矩阵损伤至少要这么多")
                    .defineInRange("min_matrix_damage", s.minDamage(), 1, Integer.MAX_VALUE);
            maxAbsorbed = builder.comment("At most this much of the summoner's matrix damage goes into the boss.",
                            "召唤时最多把召唤者的这么多矩阵损伤转给它")
                    .defineInRange("max_absorbed", s.maxAbsorbed(), 1, Integer.MAX_VALUE);
            espePerDamage = builder.comment("Effective ESPE taken from the pentacle's pillars per point of matrix damage moved, counted like pentacle cures "
                                    + "(0.5 effective is about 1.39 raw ESPE, about 0.69 on a tier-3 pentacle). No MRU is charged; in raw ESPE this costs "
                                    + "more than the Matrix Tuner's 0.5 per point.",
                            "每转 1 点矩阵损伤，从五芒星的柱子预扣多少有效 ESPE（按治腐化的折法：0.5 有效约合 1.39 原始，3 档约 0.69）。不收 MRU；"
                                    + "按原始 ESPE 算比矩阵调律器的每点 0.5 贵")
                    .defineInRange("espe_per_damage", s.espePerDamage(), 0D, 100D);
            exclusiveRadius = builder.comment("No summoning while another Matrix Specter is this close.", "这么远以内已经有矩阵之影时召不出来")
                    .defineInRange("exclusive_radius", s.exclusiveRadius(), 16, 512);
            crystalStep = builder.comment("The summoner gets one more Matrix Crystal per this much matrix damage moved (0 = no bonus).",
                            "召唤者每转进去这么多矩阵损伤，多拿 1 颗矩阵结晶（0 = 不多给）")
                    .defineInRange("crystal_step", s.crystalStep(), 0, Integer.MAX_VALUE);
            summonerAwayTicks = builder.comment("The fight fails if the summoner stays beyond pull_range (escape_range when pull_range is 0) for this many ticks.",
                            "召唤者在 pull_range 以外（pull_range 填 0 时按 escape_range）连续待满这么多刻，这一场算失败")
                    .defineInRange("summoner_away_ticks", s.summonerAwayTicks(), 20, 72_000);
            dissipateTicks = builder.comment("After a failed fight the boss fades away after this many ticks.", "失败以后多少刻散去")
                    .defineInRange("dissipate_ticks", s.dissipateTicks(), 1, 72_000);

            baseHealth = builder.comment("Base max health.", "基础生命").defineInRange("base_health", f.baseHealth(), 1D, 100_000D);
            absorbedPerHealth = builder.comment("One more max health per this much matrix damage moved into it (0 = none).",
                            "每转进去这么多矩阵损伤多 1 点生命（0 = 不加）")
                    .defineInRange("absorbed_per_health", f.absorbedPerHealth(), 0, Integer.MAX_VALUE);
            armor = builder.comment("Armor.", "护甲").defineInRange("armor", f.armor(), 0D, 30D);
            toughness = builder.comment("Armor toughness.", "护甲韧性").defineInRange("armor_toughness", f.toughness(), 0D, 20D);
            attackDamage = builder.comment("Damage of a fist blow (reduced by armor).", "双拳一下的伤害（吃护甲）")
                    .defineInRange("attack_damage", f.attackDamage(), 0D, 1000D);
            perHit = builder.comment("Damage cap per hit (0 = none).", "单次封顶（0 = 不封）").defineInRange("per_hit_cap", f.perHit(), 0D, 10_000D);
            perSecond = builder.comment("Damage it can take per second (0 = no limit).", "每秒最多挨多少（0 = 不限）")
                    .defineInRange("per_second_cap", f.perSecond(), 0D, 10_000D);
            arenaRadius = builder.comment("It stays within this distance of the pentacle center.", "它自己不离开五芒星中心这么远")
                    .defineInRange("arena_radius", f.arenaRadius(), 4D, 64D);
            pullRange = builder.comment("Fighters further than this from the pentacle center are pulled back; players within this distance of it can hurt it. "
                                    + "0 = never pull, and then escape_range sets how close you must be to hurt it.",
                            "参战者离五芒星中心超过这么远被拽回，离它这么远以内才打得动它。0 = 不拽，这时按 escape_range 算打得动的距离")
                    .defineInRange("pull_range", f.pullRange(), 0D, 128D);
            escapeRange = builder.comment("Fighters further than this leave the fight.", "超过这么远退出战斗")
                    .defineInRange("escape_range", f.escapeRange(), 8D, 256D);
            phaseShiftTicks = builder.comment("Ticks it can't be hurt while changing phase.", "换相时多少刻打不动")
                    .defineInRange("phase_shift_ticks", f.phaseShiftTicks(), 0, 400);
            enrageTicks = builder.comment("After this many ticks of fighting, its skills come faster.", "打了这么多刻以后招式冷却变短")
                    .defineInRange("enrage_ticks", f.enrageTicks(), 20, 1_000_000);
            enrageCooldown = builder.comment("Cooldown multiplier after enrage_ticks.", "那以后冷却乘多少")
                    .defineInRange("enrage_cooldown_multiplier", f.enrageCooldown(), 0.1D, 1D);
            skillInterval = builder.comment("Minimum ticks between two skills.", "两个招式之间至少隔几刻")
                    .defineInRange("skill_interval", f.skillInterval(), 10, 1200);
            experience = builder.comment("Experience dropped.", "掉多少经验").defineInRange("experience", f.experience(), 0, 10_000);

            slamDamage = builder.comment("Falling Body: flat damage (ignores armor, 1 s shadow warning).", "坠身：固定伤害（无视护甲，1 秒阴影圈预警）")
                    .defineInRange("slam_damage", k.slamDamage(), 0D, 1000D);
            slamPercent = builder.comment("Falling Body: plus this share of the target's max health.", "坠身：再加目标最大生命的这个比例")
                    .defineInRange("slam_health_percent", k.slamPercent(), 0D, 0.2D);
            pillarDamage = builder.comment("Pillar of Disorder: flat damage (ignores armor, magic, 1.5 s warning ring).",
                            "失序之柱：固定伤害（无视护甲、算魔法，1.5 秒预警圈）")
                    .defineInRange("pillar_damage", k.pillarDamage(), 0D, 1000D);
            pillarPercent = builder.comment("Pillar of Disorder: plus this share of the target's max health.", "失序之柱：再加目标最大生命的这个比例")
                    .defineInRange("pillar_health_percent", k.pillarPercent(), 0D, 0.2D);
            arcDamage = builder.comment("Matrix Arc: flat damage per person hit (1 s charge).", "矩阵电弧：每跳一人的固定伤害（1 秒蓄力）")
                    .defineInRange("arc_damage", k.arcDamage(), 0D, 1000D);
            arcPercent = builder.comment("Matrix Arc: plus this share of the target's max health.", "矩阵电弧：再加目标最大生命的这个比例")
                    .defineInRange("arc_health_percent", k.arcPercent(), 0D, 0.2D);
            arcChainRange = builder.comment("Matrix Arc only jumps to someone within this distance of the last person hit.",
                            "矩阵电弧只跳到离上一个人这么近的人身上")
                    .defineInRange("arc_chain_range", k.arcChainRange(), 0D, 64D);
            arcMaxTargets = builder.comment("Matrix Arc hits at most this many people.", "矩阵电弧最多打几人")
                    .defineInRange("arc_max_targets", k.arcMaxTargets(), 1, 16);
            convergeDamage = builder.comment("Convergence: flat damage of the shock at the end (a raised shield blocks it).",
                            "收束：最后那下冲击的固定伤害（举着盾不挨）")
                    .defineInRange("converge_damage", k.convergeDamage(), 0D, 1000D);
            convergePercent = builder.comment("Convergence: plus this share of the target's max health.", "收束：再加目标最大生命的这个比例")
                    .defineInRange("converge_health_percent", k.convergePercent(), 0D, 0.2D);
            whisperDamage = builder.comment("Whisper: flat damage if you are looking at it when the whisper ends (2 s warning).",
                            "低语：说完那一刻你还看着它就挨的固定伤害（2 秒预警）")
                    .defineInRange("whisper_damage", k.whisperDamage(), 0D, 1000D);
            whisperPercent = builder.comment("Whisper: plus this share of the target's max health.", "低语：再加目标最大生命的这个比例")
                    .defineInRange("whisper_health_percent", k.whisperPercent(), 0D, 0.2D);
            gripTicks = builder.comment("Lingering Grip lasts this many ticks unless you hit the boss.", "迟滞之握抓多久（打它一下就挣开）")
                    .defineInRange("grip_ticks", k.gripTicks(), 1, 1200);
            spikeDamageTaken = builder.comment("While a Mind Spike stands, damage it takes is multiplied by this.", "有心智钉立着时，它挨的伤害乘多少")
                    .defineInRange("spike_damage_taken", k.spikeDamageTaken(), 0D, 1D);
            maxMirrors = builder.comment("Mirror images at once.", "镜影最多同时几个").defineInRange("max_mirrors", k.maxMirrors(), 0, 8);
            maxSpikes = builder.comment("Mind Spikes at once.", "心智钉最多同时几根").defineInRange("max_spikes", k.maxSpikes(), 0, 8);
            maxPillars = builder.comment("Pillars of Disorder at once.", "失序之柱最多同时几根").defineInRange("max_pillars", k.maxPillars(), 0, 16);
            builder.pop(2);
        }

        public static Values values() {
            Values override = testOverride;
            if (override != null) {
                return override;
            }
            if (minDamage == null) {
                return DEFAULTS;
            }
            return new Values(
                    new Summon(ECConfig.get(minDamage), ECConfig.get(maxAbsorbed), ECConfig.get(espePerDamage), ECConfig.get(exclusiveRadius),
                            ECConfig.get(crystalStep), ECConfig.get(summonerAwayTicks), ECConfig.get(dissipateTicks)),
                    new Fight(ECConfig.get(baseHealth), ECConfig.get(absorbedPerHealth), ECConfig.get(armor), ECConfig.get(toughness),
                            ECConfig.get(attackDamage), ECConfig.get(perHit), ECConfig.get(perSecond), ECConfig.get(arenaRadius),
                            ECConfig.get(pullRange), ECConfig.get(escapeRange), ECConfig.get(phaseShiftTicks), ECConfig.get(enrageTicks),
                            ECConfig.get(enrageCooldown), ECConfig.get(skillInterval), ECConfig.get(experience)),
                    new Skills(ECConfig.get(slamDamage), ECConfig.get(slamPercent), ECConfig.get(pillarDamage), ECConfig.get(pillarPercent),
                            ECConfig.get(arcDamage), ECConfig.get(arcPercent), ECConfig.get(arcChainRange), ECConfig.get(arcMaxTargets),
                            ECConfig.get(convergeDamage), ECConfig.get(convergePercent), ECConfig.get(whisperDamage), ECConfig.get(whisperPercent),
                            ECConfig.get(gripTicks), ECConfig.get(spikeDamageTaken), ECConfig.get(maxMirrors), ECConfig.get(maxSpikes),
                            ECConfig.get(maxPillars)));
        }

        /** 只给 GameTest：在同一段同步代码里设、测、置回 null（别用 ConfigValue.set，文件监视器会冲掉） */
        public static void setTestOverrides(@Nullable Values values) {
            testOverride = values;
        }
    }
}
