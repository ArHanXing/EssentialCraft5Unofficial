package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.entity.DividerFieldEntity;
import com.flameforge.essentialcraft5.entity.DividerProjectileEntity;
import com.flameforge.essentialcraft5.entity.OrbitalStrikeEntity;
import com.flameforge.essentialcraft5.item.DividerGunItem;
import com.flameforge.essentialcraft5.item.OrbitalRemoteItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import org.jetbrains.annotations.Nullable;

// 两个技能实体是全息投影和两件武器共用的，别的模块只调 OrbitalStrikeEntity.spawn / DividerFieldEntity.spawn。
// 两件武器只有全息投影的稀有掉落，没有配方；音效 sound.orbital_strike 注册名不变。
// 新旧名：orbitalRemote → orbital_remote、dividerGun → divider_gun、entityorbitalstrike → orbital_strike、
// entitydivider → divider_field、entitydividerprojectile → divider_projectile。
public final class ECHoloWeapons {

    // 追踪改成 4 区块：光柱高到建筑上限，遥控器射程 32 格，站在射程边上也要看得见。
    // 位置每刻检查一次，锁定时打击点跟着目标走；原版只在位置真变了时发移动包，不动的打击每 60 刻才补一个。
    public static final DeferredHolder<EntityType<?>, EntityType<OrbitalStrikeEntity>> ORBITAL_STRIKE = ECEntities.register("orbital_strike",
            EntityType.Builder.<OrbitalStrikeEntity>of(OrbitalStrikeEntity::new, MobCategory.MISC)
                    .sized(0.3F, 0.3F).fireImmune().noSave().noSummon().clientTrackingRange(4).updateInterval(1));

    /** 原作 registerEntity(EntityDivider.class, 32, 1, true)：追踪同上改成 4 区块；不动，同步只在放下时一次 */
    public static final DeferredHolder<EntityType<?>, EntityType<DividerFieldEntity>> DIVIDER_FIELD = ECEntities.register("divider_field",
            EntityType.Builder.<DividerFieldEntity>of(DividerFieldEntity::new, MobCategory.MISC)
                    .sized(0.3F, 0.3F).fireImmune().noSave().noSummon().clientTrackingRange(4).updateInterval(Integer.MAX_VALUE));

    // 大小、追踪、同步间隔照原版雪球；不能 /summon：没有射手的弹丸落地也不会张开二分场
    public static final DeferredHolder<EntityType<?>, EntityType<DividerProjectileEntity>> DIVIDER_PROJECTILE = ECEntities.register("divider_projectile",
            EntityType.Builder.<DividerProjectileEntity>of(DividerProjectileEntity::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F).noSave().noSummon().clientTrackingRange(4).updateInterval(10));

    // 默认 essentialcraft5:hologram，写成 required: false，全息投影注册以后自动生效
    public static final TagKey<EntityType<?>> DIVIDER_IMMUNE = TagKey.create(Registries.ENTITY_TYPE, EssentialCraft5.id("divider_immune"));

    /** 轨道打击充能声（原作 SoundRegistry，第 3 刻放一次） */
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_ORBITAL_STRIKE = ECSounds.register("sound.orbital_strike");

    public static final DeferredItem<OrbitalRemoteItem> ORBITAL_REMOTE = ECItems.register("orbital_remote",
            () -> new OrbitalRemoteItem(new Item.Properties().stacksTo(1)), ItemSpec.handheld("item/tools/orbitalstrikeremote"));

    public static final DeferredItem<DividerGunItem> DIVIDER_GUN = ECItems.register("divider_gun",
            () -> new DividerGunItem(new Item.Properties().stacksTo(1)), ItemSpec.handheld("item/tools/dividinggun"));

    public static final ResourceLocation ADVANCEMENT_REMOTE = EssentialCraft5.id("main/hologram_remote");
    public static final ResourceLocation ADVANCEMENT_GUN = EssentialCraft5.id("main/hologram_gun");

    private ECHoloWeapons() {
    }

    public static void init() {
        ECConfig.general(Config::define);
    }

    // MRU、伤害、射程、延迟照原作；遥控器的冷却是新加的：原作没有冷却，带一块永恒物质按住右键每 4 刻一发。
    // 二分枪默认不打 Boss：线圈、反应堆、恶魔清怪都排除 #forge:bosses，不然凋灵 4 发削到约 19，下界之星变便宜。
    // GameTest 用 setTestOverrides 整套换掉，不许用 ConfigValue.set：服务端配置自动存盘、文件监视器后台重读会冲掉刚设的值。
    // 覆盖值是全局的，只在同一段同步代码里设、测、置回 null。
    public static final class Config {

        public record Values(int mruPerStrike, double damage, double playerDamageMultiplier, int cooldownTicks,
                             int mruPerShot, boolean affectBosses, int bossModeTicks, double lockRange) {

            // 六参数的旧构造器，后两项取默认值，旧测试照用
            public Values(int mruPerStrike, double damage, double playerDamageMultiplier, int cooldownTicks,
                          int mruPerShot, boolean affectBosses) {
                this(mruPerStrike, damage, playerDamageMultiplier, cooldownTicks, mruPerShot, affectBosses,
                        DEFAULT_BOSS_MODE_TICKS, DEFAULT_LOCK_RANGE);
            }
        }

        public static final int DEFAULT_BOSS_MODE_TICKS = 200;
        /** 锁定距离默认值（同遥控器射程） */
        public static final double DEFAULT_LOCK_RANGE = 32D;

        // MRU 与伤害照原作（10 000 / 128 / 5 000）
        public static final Values DEFAULTS = new Values(10000, 128D, 1D, 100, 5000, false, DEFAULT_BOSS_MODE_TICKS, DEFAULT_LOCK_RANGE);

        private static ModConfigSpec.IntValue mruPerStrike;
        private static ModConfigSpec.DoubleValue damage;
        private static ModConfigSpec.DoubleValue playerDamageMultiplier;
        private static ModConfigSpec.IntValue cooldownTicks;
        private static ModConfigSpec.IntValue mruPerShot;
        private static ModConfigSpec.BooleanValue affectBosses;
        private static ModConfigSpec.IntValue bossModeTicks;
        private static ModConfigSpec.DoubleValue lockRange;
        @Nullable
        private static volatile Values testOverride;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.comment("Remote Orbital Strike.", "轨道打击遥控器").push("orbital_remote");
            mruPerStrike = builder.comment("MRU spent per strike (taken from MRU storages you carry first, then from the remote itself; "
                                    + "the remote holds 20000).",
                            "每发花多少 MRU（先扣身上的储存物品，凑不够再扣遥控器自己存的；遥控器最多存 20000）")
                    .defineInRange("mru_per_strike", DEFAULTS.mruPerStrike(), 0, 1_000_000);
            damage = builder.comment("Damage dealt to every creature in the 5x5x5 cube around the target. Armor still counts; "
                                    + "Resistance, Protection enchantments and shields do not.",
                            "落点 5×5×5 内每个生物挨的伤害。护甲照算，抗性提升、保护附魔、盾不算")
                    .defineInRange("damage", DEFAULTS.damage(), 0D, 1024D);
            playerDamageMultiplier = builder.comment("Damage multiplier when the strike hits a player (PvP, teams and claims still apply). "
                                    + "0 = players are never hurt.",
                            "打到玩家时伤害再乘这个（PvP、队伍、领地照常管）；0 = 不伤玩家")
                    .defineInRange("player_damage_multiplier", DEFAULTS.playerDamageMultiplier(), 0D, 10D);
            cooldownTicks = builder.comment("Cooldown after each strike, in ticks (20 = 1 second), shared by all remotes. 0 = no cooldown.",
                            "每用一次的冷却（刻，20 = 1 秒），所有遥控器共用；0 = 没有冷却")
                    .defineInRange("cooldown_ticks", DEFAULTS.cooldownTicks(), 0, 1200);
            lockRange = builder.comment("Lock-on: when the crosshair is on a creature within this many blocks, the strike follows it and stops "
                                    + "following 10 ticks before it lands. 0 = always strike the block you aim at.",
                            "锁定：准星对着这么多格内的生物时，打击点跟着它走，落下前 10 刻定住；0 = 一律打准星对着的方块")
                    .defineInRange("lock_range", DEFAULTS.lockRange(), 0D, 64D);
            builder.pop();

            builder.comment("Divider's Gun.", "二分枪").push("divider_gun");
            mruPerShot = builder.comment("MRU spent per shot (the gun holds 20000). You need this much when you start drawing, "
                                    + "and it is spent when the shell flies.",
                            "每发花多少 MRU（二分枪最多存 20000）。开始拉的时候就要够，射出去时才扣")
                    .defineInRange("mru_per_shot", DEFAULTS.mruPerShot(), 0, 1_000_000);
            affectBosses = builder.comment("Whether fields fired by the gun also halve bosses (#forge:bosses, e.g. the Wither). "
                                    + "The Ender Dragon and the Holographic Projection are never affected.",
                            "二分枪射出的场打不打 Boss（#forge:bosses，例如凋灵）；末影龙和全息投影一律不受影响")
                    .define("affect_bosses", DEFAULTS.affectBosses());
            bossModeTicks = builder.comment("When affect_bosses is off: bosses inside the field are not halved but get Bisected (they deal half damage and receive half healing) "
                                    + "for this many ticks. 0 = bosses are not affected at all.",
                            "affect_bosses 关着时：场里的 Boss 不减半，改挂这么多刻的「二分」（造成的伤害减半、受到的治疗减半）；0 = Boss 完全不受影响")
                    .defineInRange("boss_mode_ticks", DEFAULTS.bossModeTicks(), 0, 6000);
            builder.pop();
        }

        public static Values values() {
            Values override = testOverride;
            if (override != null) {
                return override;
            }
            if (mruPerStrike == null) {
                return DEFAULTS;
            }
            return new Values(ECConfig.get(mruPerStrike), ECConfig.get(damage), ECConfig.get(playerDamageMultiplier), ECConfig.get(cooldownTicks),
                    ECConfig.get(mruPerShot), ECConfig.get(affectBosses), ECConfig.get(bossModeTicks), ECConfig.get(lockRange));
        }

        /** GameTest 用：整套换成给定的数值，null = 回到配置。同一段同步代码里设、测、置回 */
        public static void setTestOverrides(@Nullable Values values) {
            testOverride = values;
        }
    }
}
