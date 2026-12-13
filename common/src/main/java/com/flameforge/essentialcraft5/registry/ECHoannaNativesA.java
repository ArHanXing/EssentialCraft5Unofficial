package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.config.CachedServerValues;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.entity.mob.MobSpawnRules;
import com.flameforge.essentialcraft5.entity.mob.hoanna.FrostbittenEntity;
import com.flameforge.essentialcraft5.entity.mob.hoanna.HoannaScavengerEntity;
import com.flameforge.essentialcraft5.entity.mob.hoanna.ManaPrismEntity;
import com.flameforge.essentialcraft5.util.ECLandedHit;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 刷怪表权重、每群数量、天灾 / 潮汐 / 毒雾的追加在 hoanna_spawns 的数据和 HoannaSpawnHooks 里，这里只登记这一格能不能刷和附近上限。
// 刷怪蛋能改刷怪笼，改出来的来源算刷怪笼，拿不到关键掉落。
public final class ECHoannaNativesA {

    public static final DeferredHolder<EntityType<?>, EntityType<FrostbittenEntity>> FROSTBITTEN = ECEntities.register("frostbitten",
            EntityType.Builder.<FrostbittenEntity>of(FrostbittenEntity::new, MobCategory.MONSTER).sized(0.6F, 1.95F).clientTrackingRange(8));

    public static final DeferredHolder<EntityType<?>, EntityType<ManaPrismEntity>> MANA_PRISM = ECEntities.register("mana_prism",
            EntityType.Builder.<ManaPrismEntity>of(ManaPrismEntity::new, MobCategory.MONSTER).sized(0.8F, 1.2F).clientTrackingRange(8));

    public static final DeferredHolder<EntityType<?>, EntityType<HoannaScavengerEntity>> HOANNA_SCAVENGER = ECEntities.register("hoanna_scavenger",
            EntityType.Builder.<HoannaScavengerEntity>of(HoannaScavengerEntity::new, MobCategory.MONSTER).sized(0.6F, 1.95F).clientTrackingRange(8));

    public static final DeferredItem<ECEntities.SpawnEgg> FROSTBITTEN_SPAWN_EGG =
            ECEntities.spawnEgg("frostbitten_spawn_egg", FROSTBITTEN, 0x9FC3D6, 0xE8F7FF, true);
    public static final DeferredItem<ECEntities.SpawnEgg> MANA_PRISM_SPAWN_EGG =
            ECEntities.spawnEgg("mana_prism_spawn_egg", MANA_PRISM, 0x5B2A7A, 0xE07CFF, true);
    public static final DeferredItem<ECEntities.SpawnEgg> HOANNA_SCAVENGER_SPAWN_EGG =
            ECEntities.spawnEgg("hoanna_scavenger_spawn_egg", HOANNA_SCAVENGER, 0x5E5240, 0x9DB04A, true);

    // 音效（定义在 tools/sounds/echoannanativesa.json，全部指原版声音改音高 / 音量）
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_FROSTBITTEN_AMBIENT = ECSounds.register("sound.mob.frostbitten.ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_FROSTBITTEN_HURT = ECSounds.register("sound.mob.frostbitten.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_FROSTBITTEN_DEATH = ECSounds.register("sound.mob.frostbitten.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_FROSTBITTEN_BREATH_CHARGE = ECSounds.register("sound.mob.frostbitten.breath_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_FROSTBITTEN_BREATH = ECSounds.register("sound.mob.frostbitten.breath");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_FROSTBITTEN_SEAL_WARN = ECSounds.register("sound.mob.frostbitten.seal_warn");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_FROSTBITTEN_SEAL = ECSounds.register("sound.mob.frostbitten.seal");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_FROSTBITTEN_SHIELD = ECSounds.register("sound.mob.frostbitten.shield");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_PRISM_AMBIENT = ECSounds.register("sound.mob.mana_prism.ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_PRISM_HURT = ECSounds.register("sound.mob.mana_prism.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_PRISM_DEATH = ECSounds.register("sound.mob.mana_prism.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_PRISM_LOCK = ECSounds.register("sound.mob.mana_prism.lock");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_PRISM_SHOOT = ECSounds.register("sound.mob.mana_prism.shoot");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SCAVENGER_AMBIENT = ECSounds.register("sound.mob.hoanna_scavenger.ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SCAVENGER_HURT = ECSounds.register("sound.mob.hoanna_scavenger.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SCAVENGER_DEATH = ECSounds.register("sound.mob.hoanna_scavenger.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SCAVENGER_AIM = ECSounds.register("sound.mob.hoanna_scavenger.aim");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SCAVENGER_SHOOT = ECSounds.register("sound.mob.hoanna_scavenger.shoot");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SCAVENGER_STIM = ECSounds.register("sound.mob.hoanna_scavenger.stim");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SCAVENGER_FLARE = ECSounds.register("sound.mob.hoanna_scavenger.flare");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SCAVENGER_SHIELD = ECSounds.register("sound.mob.hoanna_scavenger.shield");

    public static final int FROSTBITTEN_NEARBY_RADIUS = 48;
    // 地脉风暴追加的那一条另按 hoanna_spawns.storm_prism_max_nearby 算，见 ManaPrismEntity.checkPrismSpawnRulesCapped
    public static final int PRISM_NEARBY_RADIUS = 64;
    // 白天也刷，所以上限压低
    public static final int SCAVENGER_NEARBY_RADIUS = 64;

    private ECHoannaNativesA() {
    }

    public static void init() {
        ECConfig.general(Config::define);
        ECEntities.attributes(FROSTBITTEN, FrostbittenEntity::createAttributes);
        ECEntities.attributes(MANA_PRISM, ManaPrismEntity::createAttributes);
        ECEntities.attributes(HOANNA_SCAVENGER, HoannaScavengerEntity::createAttributes);
        // 霜蚀者、棱晶照原版怪物（夜里 / 暗处）；拾荒者另外放行露天、y ≥ surface_min_y 的地表（白天也刷），见 HoannaScavengerEntity.checkScavengerSpawnRules
        ECEntities.spawnPlacement(FROSTBITTEN, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                MobSpawnRules.capped(FrostbittenEntity::checkFrostbittenSpawnRules, () -> FROSTBITTEN_NEARBY_RADIUS, () -> Config.frost().nearbyCap()));
        ECEntities.spawnPlacement(MANA_PRISM, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                ManaPrismEntity::checkPrismSpawnRulesCapped);
        ECEntities.spawnPlacement(HOANNA_SCAVENGER, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                MobSpawnRules.capped(HoannaScavengerEntity::checkScavengerSpawnRules, () -> SCAVENGER_NEARBY_RADIUS,
                        () -> Config.scavenger().nearbyCap()));
    }

    // LOWEST 加 ECLandedHit.landed，打实以后才加副作用：被混合端插件或别的模组拦下的那一下什么都不加
    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class HoannaNativesAEvents {

        private HoannaNativesAEvents() {
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void hoannaNativesAHitLanded(LivingDamageEvent.Post event) {
            DamageSource source = event.getSource();
            Entity attacker = source.getEntity();
            if (!(attacker instanceof FrostbittenEntity) && !(attacker instanceof HoannaScavengerEntity)) {
                return;
            }
            if (event.getEntity().level().isClientSide || !ECLandedHit.landed(event)) {
                return;
            }
            if (attacker instanceof FrostbittenEntity frost && FrostbittenEntity.isMeleeFrom(source, frost)) {
                frost.chill(event.getEntity(), Config.frost().freezePerHit());
            } else if (attacker instanceof HoannaScavengerEntity scavenger && event.getEntity() instanceof ServerPlayer player
                    && !(player instanceof FakePlayer)) {
                scavenger.irradiate(player, source);
            }
        }
    }

    // 生命、护甲、攻击在 finalizeSpawn 时按配置设成基础值，已经在世界里的怪不跟着改；别的数值每次用到时读。
    // 读数一律走 frost() / prism() / scavenger()，GameTest 的覆盖值优先。
    public static final class Config {

        public record FrostValues(double maxHealth, double armor, double attackDamage, int freezePerHit, int breathInterval, int breathCharge,
                                  double breathRange, double breathDamage, double breathHealthPercent, int breathFreeze, int sealInterval,
                                  int sealWarning, double sealRadius, int sealTicks, double shieldMeleeReduction, int nearbyCap) {
        }

        public static final FrostValues FROST_DEFAULTS = new FrostValues(44D, 6D, 8D, 60, 240, 20, 5D, 4D, 0.05D, 80, 300, 20, 3D, 40, 0.3D, 8);

        public record PrismValues(double maxHealth, double armor, double beamDamage, double beamHealthPercent, int lockInterval, int lockTicks,
                                  double beamRange, double keepMin, double keepMax, int eliteBeams, double eliteSpread, int nearbyCap) {
        }

        public static final PrismValues PRISM_DEFAULTS = new PrismValues(30D, 12D, 5D, 0.03D, 80, 30, 20D, 8D, 14D, 3, 15D, 5);

        public record ScavengerValues(double maxHealth, double armor, double crowbarDamage, double rifleDamage, double rifleChance, int rifleAim,
                                      double rifleRange, int rifleRest, int crowbarDose, int rifleDose, double stimHealth, int stimTicks,
                                      int stimCooldown, int eliteSummonCount, double eliteFlareHealth, int surfaceMinY, int nearbyCap) {
        }

        public static final ScavengerValues SCAVENGER_DEFAULTS = new ScavengerValues(36D, 8D, 9D, 6D, 0.5D, 40, 15D, 30, 150, 300, 0.25D, 60,
                1200, 2, 0.5D, 60, 4);

        private static ModConfigSpec.DoubleValue frostHealth;
        private static ModConfigSpec.DoubleValue frostArmor;
        private static ModConfigSpec.DoubleValue frostAttack;
        private static ModConfigSpec.IntValue frostFreezePerHit;
        private static ModConfigSpec.IntValue frostBreathInterval;
        private static ModConfigSpec.IntValue frostBreathCharge;
        private static ModConfigSpec.DoubleValue frostBreathRange;
        private static ModConfigSpec.DoubleValue frostBreathDamage;
        private static ModConfigSpec.DoubleValue frostBreathPercent;
        private static ModConfigSpec.IntValue frostBreathFreeze;
        private static ModConfigSpec.IntValue frostSealInterval;
        private static ModConfigSpec.IntValue frostSealWarning;
        private static ModConfigSpec.DoubleValue frostSealRadius;
        private static ModConfigSpec.IntValue frostSealTicks;
        private static ModConfigSpec.DoubleValue frostShieldReduction;
        private static ModConfigSpec.IntValue frostNearbyCap;

        private static ModConfigSpec.DoubleValue prismHealth;
        private static ModConfigSpec.DoubleValue prismArmor;
        private static ModConfigSpec.DoubleValue prismBeamDamage;
        private static ModConfigSpec.DoubleValue prismBeamPercent;
        private static ModConfigSpec.IntValue prismLockInterval;
        private static ModConfigSpec.IntValue prismLockTicks;
        private static ModConfigSpec.DoubleValue prismBeamRange;
        private static ModConfigSpec.DoubleValue prismKeepMin;
        private static ModConfigSpec.DoubleValue prismKeepMax;
        private static ModConfigSpec.IntValue prismEliteBeams;
        private static ModConfigSpec.DoubleValue prismEliteSpread;
        private static ModConfigSpec.IntValue prismNearbyCap;

        private static ModConfigSpec.DoubleValue scavHealth;
        private static ModConfigSpec.DoubleValue scavArmor;
        private static ModConfigSpec.DoubleValue scavCrowbarDamage;
        private static ModConfigSpec.DoubleValue scavRifleDamage;
        private static ModConfigSpec.DoubleValue scavRifleChance;
        private static ModConfigSpec.IntValue scavRifleAim;
        private static ModConfigSpec.DoubleValue scavRifleRange;
        private static ModConfigSpec.IntValue scavRifleRest;
        private static ModConfigSpec.IntValue scavCrowbarDose;
        private static ModConfigSpec.IntValue scavRifleDose;
        private static ModConfigSpec.DoubleValue scavStimHealth;
        private static ModConfigSpec.IntValue scavStimTicks;
        private static ModConfigSpec.IntValue scavStimCooldown;
        private static ModConfigSpec.IntValue scavEliteSummonCount;
        private static ModConfigSpec.DoubleValue scavEliteFlareHealth;
        private static ModConfigSpec.IntValue scavSurfaceMinY;
        private static ModConfigSpec.IntValue scavNearbyCap;

        @Nullable
        private static volatile FrostValues testFrost;
        @Nullable
        private static volatile PrismValues testPrism;
        @Nullable
        private static volatile ScavengerValues testScavenger;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            FrostValues frost = FROST_DEFAULTS;
            builder.comment("Frostbitten: frozen human remains of the Frozen Corrupted Lands in Hoanna.",
                    "霜蚀者：海纳尔冰冻腐化之地里冻在冰壳里的人形遗骸").push(List.of(ECMobFramework.CONFIG_SECTION, "frostbitten"));
            frostHealth = builder.comment("Max health (set when it spawns).", "最大生命（生成时设好）")
                    .defineInRange("max_health", frost.maxHealth(), 1D, 1024D);
            frostArmor = builder.comment("Armor (set when it spawns).", "护甲（生成时设好）")
                    .defineInRange("armor", frost.armor(), 0D, 30D);
            frostAttack = builder.comment("Melee damage (set when it spawns; elites x elite_attack_multiplier).",
                            "近战伤害（生成时设好；精英再乘 elite_attack_multiplier）")
                    .defineInRange("attack_damage", frost.attackDamage(), 0D, 100D);
            frostFreezePerHit = builder.comment("Freeze ticks added to a target its melee hit lands on (0 = none). Leather armor protects as in vanilla.",
                            "近战打中时给目标加几刻冰冻（0 = 不冻）。穿皮革护甲的照原版不会冻")
                    .defineInRange("freeze_per_hit", frost.freezePerHit(), 0, 600);
            frostBreathInterval = builder.comment("Ticks between two Frost Breaths (0 = never).", "两口冰息之间隔几刻（0 = 不吐）")
                    .defineInRange("breath_interval", frost.breathInterval(), 0, 12_000);
            frostBreathCharge = builder.comment("Ticks a Frost Breath charges (the mist gathers at its mouth).", "冰息蓄力几刻（白雾往嘴边聚）")
                    .defineInRange("breath_charge", frost.breathCharge(), 1, 200);
            frostBreathRange = builder.comment("Reach of the Frost Breath cone in front of it (blocks).", "冰息往前喷多远（格，前方 90° 锥形）")
                    .defineInRange("breath_range", frost.breathRange(), 1D, 16D);
            frostBreathDamage = builder.comment("Flat damage of the Frost Breath (ignores armor).", "冰息的固定伤害（无视护甲）")
                    .defineInRange("breath_damage", frost.breathDamage(), 0D, 100D);
            frostBreathPercent = builder.comment("Frost Breath also deals this share of the target's max health.", "冰息另加目标最大生命的这个比例")
                    .defineInRange("breath_health_percent", frost.breathHealthPercent(), 0D, 0.2D);
            frostBreathFreeze = builder.comment("Freeze ticks the Frost Breath adds.", "冰息给目标加几刻冰冻")
                    .defineInRange("breath_freeze_ticks", frost.breathFreeze(), 0, 600);
            frostSealInterval = builder.comment("Ticks between two Ice Seals of the elite (Frost Coffin Warden) (0 = never).",
                            "霜棺督卫两次冰封之间隔几刻（0 = 不冰封）")
                    .defineInRange("elite_seal_interval", frost.sealInterval(), 0, 12_000);
            frostSealWarning = builder.comment("Ticks the ice ring shows on the ground before an Ice Seal.", "冰封前地上的冰圈亮几刻")
                    .defineInRange("elite_seal_warning", frost.sealWarning(), 1, 200);
            frostSealRadius = builder.comment("Radius of the Ice Seal (blocks).", "冰封的半径（格）")
                    .defineInRange("elite_seal_radius", frost.sealRadius(), 1D, 12D);
            frostSealTicks = builder.comment("Ticks an Ice Seal keeps you fully frozen and slowed.", "冰封让你冻透、走不动几刻")
                    .defineInRange("elite_seal_ticks", frost.sealTicks(), 1, 400);
            frostShieldReduction = builder.comment("Share of melee damage the Warden's ice shield blocks from the front (projectiles from the front are always blocked).",
                            "霜棺督卫的冰盾正面挡掉多少近战伤害（0~1；正面来的弹射物一律挡下）")
                    .defineInRange("elite_shield_melee_reduction", frost.shieldMeleeReduction(), 0D, 1D);
            frostNearbyCap = builder.comment("Natural spawning stops when this many are within 48 blocks.", "自然生成时 48 格内已有这么多只就不刷")
                    .defineInRange("nearby_cap", frost.nearbyCap(), 1, 64);
            builder.pop(2);

            PrismValues prism = PRISM_DEFAULTS;
            builder.comment("Mana Prism: floating crystal of the Mana Corrupted Lands in Hoanna.",
                    "浮游棱晶：海纳尔魔力腐化之地里飘着的晶体").push(List.of(ECMobFramework.CONFIG_SECTION, "mana_prism"));
            prismHealth = builder.comment("Max health (set when it spawns).", "最大生命（生成时设好）")
                    .defineInRange("max_health", prism.maxHealth(), 1D, 1024D);
            prismArmor = builder.comment("Armor (set when it spawns).", "护甲（生成时设好）")
                    .defineInRange("armor", prism.armor(), 0D, 30D);
            prismBeamDamage = builder.comment("Flat damage of one beam.", "一道光束的固定伤害")
                    .defineInRange("beam_damage", prism.beamDamage(), 0D, 100D);
            prismBeamPercent = builder.comment("A beam also deals this share of the target's max health.", "光束另加目标最大生命的这个比例")
                    .defineInRange("beam_health_percent", prism.beamHealthPercent(), 0D, 0.2D);
            prismLockInterval = builder.comment("Ticks between two lock-ons.", "两次锁定之间隔几刻")
                    .defineInRange("lock_interval", prism.lockInterval(), 20, 12_000);
            prismLockTicks = builder.comment("Ticks it holds a lock before firing; the beam goes where it was aimed when the lock began.",
                            "锁定多少刻以后开火；光束沿锁定开始那一刻的方向射出")
                    .defineInRange("lock_ticks", prism.lockTicks(), 1, 200);
            prismBeamRange = builder.comment("Beam range; it only locks on targets this close (blocks).", "光束射程，也只锁这么近的目标（格）")
                    .defineInRange("beam_range", prism.beamRange(), 4D, 64D);
            prismKeepMin = builder.comment("It tries to stay at least this far from its target (blocks).", "它想离目标至少几格")
                    .defineInRange("keep_min_distance", prism.keepMin(), 1D, 32D);
            prismKeepMax = builder.comment("It tries to stay at most this far from its target (blocks).", "它想离目标至多几格")
                    .defineInRange("keep_max_distance", prism.keepMax(), 1D, 32D);
            prismEliteBeams = builder.comment("Beams per volley of the elite (Prism Cluster), fanned out.", "棱晶集束一次射几束（扇形排开）")
                    .defineInRange("elite_beams", prism.eliteBeams(), 1, 7);
            prismEliteSpread = builder.comment("Degrees between two neighbouring beams of the Prism Cluster.", "棱晶集束相邻两束之间差几度")
                    .defineInRange("elite_spread_degrees", prism.eliteSpread(), 1D, 45D);
            prismNearbyCap = builder.comment("Natural spawning stops when this many are within 64 blocks.", "自然生成时 64 格内已有这么多只就不刷")
                    .defineInRange("nearby_cap", prism.nearbyCap(), 1, 64);
            builder.pop(2);

            ScavengerValues scav = SCAVENGER_DEFAULTS;
            builder.comment("Remnant Scavenger: survivor in rags and a gas mask, found in the Dread Lands and Hoanna deserts, by day as well.",
                    "遗民拾荒者：裹着破布、戴防毒面具的遗民，恐惧之地和海纳尔沙漠里白天也有").push(List.of(ECMobFramework.CONFIG_SECTION, "hoanna_scavenger"));
            scavHealth = builder.comment("Max health (set when it spawns).", "最大生命（生成时设好）")
                    .defineInRange("max_health", scav.maxHealth(), 1D, 1024D);
            scavArmor = builder.comment("Armor (set when it spawns).", "护甲（生成时设好）")
                    .defineInRange("armor", scav.armor(), 0D, 30D);
            scavCrowbarDamage = builder.comment("Crowbar damage (set when it spawns; elites x elite_attack_multiplier).",
                            "撬棍伤害（生成时设好；精英再乘 elite_attack_multiplier）")
                    .defineInRange("crowbar_damage", scav.crowbarDamage(), 0D, 100D);
            scavRifleDamage = builder.comment("Damage of one rifle shot (set when it spawns; elites x elite_attack_multiplier).",
                            "步枪一发的伤害（生成时设好；精英再乘 elite_attack_multiplier）")
                    .defineInRange("rifle_damage", scav.rifleDamage(), 0D, 100D);
            scavRifleChance = builder.comment("Chance to carry a rifle instead of a crowbar (decided once when it spawns).", "生成时拿步枪的几率（其余拿撬棍，生成时定好）")
                    .defineInRange("rifle_chance", scav.rifleChance(), 0D, 1D);
            scavRifleAim = builder.comment("Ticks it aims before a rifle shot.", "步枪瞄多少刻才开火")
                    .defineInRange("rifle_aim_ticks", scav.rifleAim(), 1, 200);
            scavRifleRange = builder.comment("Rifle range (blocks).", "步枪射程（格）")
                    .defineInRange("rifle_range", scav.rifleRange(), 2D, 48D);
            scavRifleRest = builder.comment("Ticks it waits after a shot before aiming again.", "开完一枪以后歇几刻再瞄")
                    .defineInRange("rifle_rest_ticks", scav.rifleRest(), 0, 600);
            scavCrowbarDose = builder.comment("Radiation dose a landed crowbar hit adds to a player (times the player's radiation vulnerability).",
                            "撬棍打中玩家时加的辐射剂量（乘玩家的辐射易伤）")
                    .defineInRange("crowbar_dose", scav.crowbarDose(), 0, 100_000);
            scavRifleDose = builder.comment("Radiation dose a landed rifle shot adds to a player (times the player's radiation vulnerability).",
                            "步枪打中玩家时加的辐射剂量（乘玩家的辐射易伤）")
                    .defineInRange("rifle_dose", scav.rifleDose(), 0, 100_000);
            scavStimHealth = builder.comment("It injects a stim when its health drops to this share of its max health (0 = never).",
                            "生命剩到最大生命的这个比例以下就打针（0 = 不打）")
                    .defineInRange("stim_health", scav.stimHealth(), 0D, 1D);
            scavStimTicks = builder.comment("Ticks of Regeneration II a stim gives.", "一针给几刻再生 II")
                    .defineInRange("stim_ticks", scav.stimTicks(), 1, 1200);
            scavStimCooldown = builder.comment("Ticks after a stim before it can inject another.", "打完一针以后隔几刻才能再打")
                    .defineInRange("stim_cooldown", scav.stimCooldown(), 0, 72_000);
            scavEliteSummonCount = builder.comment("Scavengers the Remnant Captain's flare calls in (0 = no flare).", "遗民队长的信号弹叫来几名（0 = 不打信号弹）")
                    .defineInRange("elite_summon_count", scav.eliteSummonCount(), 0, 8);
            scavEliteFlareHealth = builder.comment("The Captain fires its flare the first time its health drops to this share of its max health.",
                            "遗民队长第一次被打到最大生命的这个比例以下时打信号弹")
                    .defineInRange("elite_flare_health", scav.eliteFlareHealth(), 0.05D, 1D);
            scavSurfaceMinY = builder.comment("Lowest y where scavengers spawn in daylight (open sky above, any light level).",
                            "白天也刷的地表变体最低要多高（头顶露天、亮度不限）")
                    .defineInRange("surface_min_y", scav.surfaceMinY(), -64, 320);
            scavNearbyCap = builder.comment("Natural spawning stops when this many are within 64 blocks.", "自然生成时 64 格内已有这么多只就不刷")
                    .defineInRange("nearby_cap", scav.nearbyCap(), 1, 64);
            builder.pop(2);
        }

        /** 按配置版本号缓存的 frost()（tick 里每刻读，命中时不分配） */
        private static final CachedServerValues<FrostValues> FROST_CACHE = new CachedServerValues<>();

        public static FrostValues frost() {
            FrostValues override = testFrost;
            if (override != null) {
                return override;
            }
            if (frostHealth == null) {
                return FROST_DEFAULTS;
            }
            return FROST_CACHE.get(() -> new FrostValues(ECConfig.get(frostHealth), ECConfig.get(frostArmor), ECConfig.get(frostAttack), ECConfig.get(frostFreezePerHit),
                    ECConfig.get(frostBreathInterval), ECConfig.get(frostBreathCharge), ECConfig.get(frostBreathRange), ECConfig.get(frostBreathDamage),
                    ECConfig.get(frostBreathPercent), ECConfig.get(frostBreathFreeze), ECConfig.get(frostSealInterval), ECConfig.get(frostSealWarning),
                    ECConfig.get(frostSealRadius), ECConfig.get(frostSealTicks), ECConfig.get(frostShieldReduction), ECConfig.get(frostNearbyCap)));
        }

        /** 按配置版本号缓存的 prism()（tick 里每刻读，命中时不分配） */
        private static final CachedServerValues<PrismValues> PRISM_CACHE = new CachedServerValues<>();

        public static PrismValues prism() {
            PrismValues override = testPrism;
            PrismValues values;
            if (override != null) {
                values = override;
            } else if (prismHealth == null) {
                values = PRISM_DEFAULTS;
            } else {
                values = PRISM_CACHE.get(() -> new PrismValues(ECConfig.get(prismHealth), ECConfig.get(prismArmor), ECConfig.get(prismBeamDamage),
                        ECConfig.get(prismBeamPercent), ECConfig.get(prismLockInterval), ECConfig.get(prismLockTicks), ECConfig.get(prismBeamRange),
                        ECConfig.get(prismKeepMin), ECConfig.get(prismKeepMax), ECConfig.get(prismEliteBeams), ECConfig.get(prismEliteSpread),
                        ECConfig.get(prismNearbyCap)));
            }
            if (values.keepMin() > values.keepMax()) {
                values = new PrismValues(values.maxHealth(), values.armor(), values.beamDamage(), values.beamHealthPercent(), values.lockInterval(),
                        values.lockTicks(), values.beamRange(), values.keepMax(), values.keepMax(), values.eliteBeams(), values.eliteSpread(),
                        values.nearbyCap());
            }
            return values;
        }

        /** 按配置版本号缓存的 scavenger()（tick 里每刻读，命中时不分配） */
        private static final CachedServerValues<ScavengerValues> SCAVENGER_CACHE = new CachedServerValues<>();

        public static ScavengerValues scavenger() {
            ScavengerValues override = testScavenger;
            if (override != null) {
                return override;
            }
            if (scavHealth == null) {
                return SCAVENGER_DEFAULTS;
            }
            return SCAVENGER_CACHE.get(() -> new ScavengerValues(ECConfig.get(scavHealth), ECConfig.get(scavArmor), ECConfig.get(scavCrowbarDamage),
                    ECConfig.get(scavRifleDamage), ECConfig.get(scavRifleChance), ECConfig.get(scavRifleAim), ECConfig.get(scavRifleRange),
                    ECConfig.get(scavRifleRest), ECConfig.get(scavCrowbarDose), ECConfig.get(scavRifleDose), ECConfig.get(scavStimHealth),
                    ECConfig.get(scavStimTicks), ECConfig.get(scavStimCooldown), ECConfig.get(scavEliteSummonCount),
                    ECConfig.get(scavEliteFlareHealth), ECConfig.get(scavSurfaceMinY), ECConfig.get(scavNearbyCap)));
        }

        /** 只给 GameTest：在同一段同步代码里设、测、置回 null（别用 ConfigValue.set，文件监视器会冲掉） */
        public static void setTestFrost(@Nullable FrostValues values) {
            testFrost = values;
        }

        /** 只给 GameTest：同上 */
        public static void setTestPrism(@Nullable PrismValues values) {
            testPrism = values;
        }

        /** 只给 GameTest：同上 */
        public static void setTestScavenger(@Nullable ScavengerValues values) {
            testScavenger = values;
        }
    }
}
