package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.HolopadBlock;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.entity.ArmorDestroyerEntity;
import com.flameforge.essentialcraft5.entity.HologramEntity;
import com.flameforge.essentialcraft5.entity.PlayerCloneEntity;
import com.flameforge.essentialcraft5.util.ECFlight;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import org.jetbrains.annotations.Nullable;

// robocalypse 原作把曲名拼错了，改叫 music_disc_ropocalypse；配方照 1.10.2 代码配方（中间永恒物质、下面富神经元护板）。
// 唱片是 Kevin MacLeod 的「Ropocolypse 2」（incompetech.com，CC BY 4.0，署名在 CREDITS 的 Music 一节）；
// 进 c:music_discs，不进 creeper_drop_music_discs（原作苦力怕不掉它）；魔力唱片机按 jukebox_playable 组件收，自动认它。
// 音效文件是原作随 Boss 加入的，原样收录；原作的 sound.mob.hologram.start 注册了从没播放过，不导入。
public final class ECHologram {

    /** 全息唱片长度：107.04 秒 × 20 取整 */
    public static final int DISC_LENGTH_TICKS = 2141;
    /**
     * 唱片机比较器输出（1.20.1 每张唱片自己给一个 1~15 的数）。原作 1.12 的比较器输出按物品数字 id 推算，模组唱片的数没有意义，这里取 15
     */
    public static final int DISC_COMPARATOR = 15;

    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_STOP = ECSounds.register("sound.mob.hologram.stop");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_DAMAGE_MELEE = ECSounds.register("sound.mob.hologram.damage.melee");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_DAMAGE_PROJECTILE = ECSounds.register("sound.mob.hologram.damage.projectile");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SHUTDOWN = ECSounds.register("sound.mob.hologram.shutdown");
    /** 全息唱片与 Boss 战音乐（Boss 战音乐由 client/sound/HologramMusicSound 绑在实体上循环放，声音类别 RECORDS） */
    public static final DeferredHolder<SoundEvent, SoundEvent> RECORD = ECSounds.register("records.hologram");

    /** 唱片的长度、比较器输出、音效在数据包 jukebox_song/ropocalypse.json 里，和上面两个常量保持一致 */
    public static final ResourceKey<JukeboxSong> DISC_SONG =
            ResourceKey.create(Registries.JUKEBOX_SONG, EssentialCraft5.id("ropocalypse"));

    public static final DeferredItem<Item> MUSIC_DISC_ROPOCALYPSE = ECItems.register("music_disc_ropocalypse",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.RARE).jukeboxPlayable(DISC_SONG)),
            ItemSpec.generated("item/record_holobattle").tags(Tags.Items.MUSIC_DISCS));

    public static final ResourceLocation ADVANCEMENT_HOLOGRAM = EssentialCraft5.id("main/hologram");
    // 条件同上，另要四个盔甲槽全空；原作只写了注释，没发过
    public static final ResourceLocation ADVANCEMENT_HOLOGRAM_BIG = EssentialCraft5.id("main/hologram_big");
    public static final String ADVANCEMENT_CRITERION = "defeated";

    // 原作 Material.ROCK 要镐子才掉，这里照五芒星的先例空手也掉自己：
    // 它要一颗下界之星和一个虚空核心，徒手敲掉就没了太亏。
    public static final DeferredBlock<HolopadBlock> HOLOPAD = ECBlocks.register("holopad",
            () -> new HolopadBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .instrument(NoteBlockInstrument.BASEDRUM)
                    .sound(SoundType.STONE)
                    .strength(1F, ECBlocks.legacyResistance(1F, 1F, true))),
            BlockSpec.of((provider, block) -> provider.simpleBlockWithItem(block,
                    provider.models().slab(provider.name(block), provider.tex("block/holopad"), provider.tex("block/holopad"),
                            provider.tex("block/holopad")))));

    // 追踪改成 5 区块：参战者离到 64 格脱战之前都看得到血条、听得到音乐。
    // 不实现 Enemy，同恶魔，本模组只打敌对生物的东西都不打它；MISC 类别不占怪物刷怪上限，和平难度由它自己消失。
    public static final DeferredHolder<EntityType<?>, EntityType<HologramEntity>> HOLOGRAM = ECEntities.register("hologram",
            EntityType.Builder.<HologramEntity>of(HologramEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F).fireImmune().clientTrackingRange(5).updateInterval(3));

    // 原作继承僵尸，这里继承 Monster；只活 10 秒，不存盘
    public static final DeferredHolder<EntityType<?>, EntityType<PlayerCloneEntity>> PLAYER_CLONE = ECEntities.register("player_clone",
            EntityType.Builder.<PlayerCloneEntity>of(PlayerCloneEntity::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.95F).noSave().clientTrackingRange(4).updateInterval(3));

    // 同步照原版投掷物（10 刻、带速度）；不能 /summon：没有放出它的全息投影就认不出参战者，谁也打不中
    public static final DeferredHolder<EntityType<?>, EntityType<ArmorDestroyerEntity>> ARMOR_DESTROYER = ECEntities.register("armor_destroyer",
            EntityType.Builder.<ArmorDestroyerEntity>of(ArmorDestroyerEntity::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F).noSave().noSummon().clientTrackingRange(4).updateInterval(10));

    /** 蛋壳取 boss.png 的暗紫红，斑点取二分场的品红（原作刷怪蛋是纯白的） */
    public static final int HOLOGRAM_EGG_BACKGROUND = 0x2C2027;
    public static final int HOLOGRAM_EGG_HIGHLIGHT = 0xFF00FF;
    /** 蛋壳取史蒂夫上衣的青色，斑点取裤子的蓝紫 */
    public static final int PLAYER_CLONE_EGG_BACKGROUND = 0x00A8A8;
    public static final int PLAYER_CLONE_EGG_HIGHLIGHT = 0x463AA5;

    /** 只放创造栏、点刷怪笼不改类型；全息投影来自刷怪蛋 / 发射器时照样查维度和 64 格（{@code entity/HologramEvents}） */
    public static final DeferredItem<ECEntities.SpawnEgg> HOLOGRAM_SPAWN_EGG =
            ECEntities.spawnEgg("hologram_spawn_egg", HOLOGRAM, HOLOGRAM_EGG_BACKGROUND, HOLOGRAM_EGG_HIGHLIGHT);
    public static final DeferredItem<ECEntities.SpawnEgg> PLAYER_CLONE_SPAWN_EGG =
            ECEntities.spawnEgg("player_clone_spawn_egg", PLAYER_CLONE, PLAYER_CLONE_EGG_BACKGROUND, PLAYER_CLONE_EGG_HIGHLIGHT);

    private ECHologram() {
    }

    // 顺带接审判庭套装；ECInquisitorium.init() 只生效一次，另接一行也不会重复登记
    public static void init() {
        ECEntities.attributes(HOLOGRAM, HologramEntity::createAttributes);
        ECEntities.attributes(PLAYER_CLONE, PlayerCloneEntity::createAttributes);
        ECConfig.general(Config::define);
        ECFlight.registerSuppressor(HologramEntity::isEngaged);
        ECInquisitorium.init();
    }

    // 封顶都能调回原作：max_damage_per_hit 0 = 不封顶，orbital_max_damage 1024 时原作 10 发翻到 512 不受影响。
    // GameTest 用 setTestOverrides 整套换掉，不碰真配置，设、用、置回都在同一段同步代码里。
    public static final class Config {

        public record Values(double maxHealth, double maxDamagePerHit, double orbitalMaxDamage, double cloneMaxAttackDamage,
                             int maxClones, int maxArmorDestroyers, int maxDividers, int escapeRange, int abandonTicks,
                             boolean otherDimensions) {

            public Values withOtherDimensions(boolean value) {
                return new Values(maxHealth, maxDamagePerHit, orbitalMaxDamage, cloneMaxAttackDamage, maxClones, maxArmorDestroyers,
                        maxDividers, escapeRange, abandonTicks, value);
            }
        }

        public static final Values DEFAULTS = new Values(400D, 40D, 32D, 10D, 12, 40, 12, 64, 600, false);

        private static ModConfigSpec.DoubleValue maxHealth;
        private static ModConfigSpec.DoubleValue maxDamagePerHit;
        private static ModConfigSpec.DoubleValue orbitalMaxDamage;
        private static ModConfigSpec.DoubleValue cloneMaxAttackDamage;
        private static ModConfigSpec.IntValue maxClones;
        private static ModConfigSpec.IntValue maxArmorDestroyers;
        private static ModConfigSpec.IntValue maxDividers;
        private static ModConfigSpec.IntValue escapeRange;
        private static ModConfigSpec.IntValue abandonTicks;
        private static ModConfigSpec.BooleanValue otherDimensions;
        @Nullable
        private static volatile Values testOverride;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.comment("Holopad and the Holographic Projection boss.", "全息投影台与全息投影 Boss").push("hologram");
            maxHealth = builder.comment("Max health of a Holographic Projection (400 = original). Applies to newly summoned ones.",
                            "全息投影的最大生命（原作 400）。只对新召出来的生效")
                    .defineInRange("max_health", DEFAULTS.maxHealth(), 1D, 1024D);
            maxDamagePerHit = builder.comment("Most damage it takes from a single hit (0 = no cap, as original).",
                            "它一下最多挨多少伤害（0 = 不封顶，同原作）")
                    .defineInRange("max_damage_per_hit", DEFAULTS.maxDamagePerHit(), 0D, 1024D);
            orbitalMaxDamage = builder.comment("Cap of the doubling orbital strikes of its multiplication attack (1024 = original, 1 doubling to 512).",
                            "乘法攻击里轨道打击每发翻倍的封顶（1024 = 原作，从 1 翻到 512）")
                    .defineInRange("orbital_max_damage", DEFAULTS.orbitalMaxDamage(), 1D, 1024D);
            cloneMaxAttackDamage = builder.comment("Most attack damage of a player clone (3 + the copied weapon; before difficulty scaling).",
                            "玩家克隆体的攻击力上限（3 + 被复制的武器加成；难度缩放之前）")
                    .defineInRange("clone_max_attack_damage", DEFAULTS.cloneMaxAttackDamage(), 1D, 100D);
            maxClones = builder.comment("Most player clones alive at once per Holographic Projection.", "每只全息投影同时最多几只玩家克隆体")
                    .defineInRange("max_clones", DEFAULTS.maxClones(), 0, 64);
            maxArmorDestroyers = builder.comment("Most armor destroyers in flight at once per Holographic Projection.",
                            "每只全息投影同时最多几发护甲破坏者")
                    .defineInRange("max_armor_destroyers", DEFAULTS.maxArmorDestroyers(), 0, 256);
            maxDividers = builder.comment("Most divider fields at once per Holographic Projection.", "每只全息投影同时最多几个二分场")
                    .defineInRange("max_dividers", DEFAULTS.maxDividers(), 0, 64);
            escapeRange = builder.comment("A fighter farther than this (blocks) leaves the fight; between 24 and this they are pulled back.",
                            "参战者离它超过几格就脱战；24 格到这个距离之间会被拉回")
                    .defineInRange("escape_range", DEFAULTS.escapeRange(), 24, 256);
            abandonTicks = builder.comment("Ticks with nobody fighting before it shuts down (a holopad-summoned one drops its holopad back).",
                            "Also: a fighter beyond the pull-back distance who can't be pulled back (spot blocked, not allowed to build there, teleport stopped)",
                            "for this long in a row leaves the fight.",
                            "没人参战多少 tick 后它消失（投影台召出来的掉回投影台）。",
                            "参战者在拉回距离以外、连着这么久拉不回来（落点被堵、他在落点没有权限、传送被拦），也按脱战移出")
                    .defineInRange("abandon_ticks", DEFAULTS.abandonTicks(), 100, 72_000);
            otherDimensions = builder.comment("Allow summoning outside Hoanna (holopad and spawn egg; original AllowHologramInOtherDimensions).",
                            "海纳尔以外的维度也能召唤（投影台和刷怪蛋；原作 AllowHologramInOtherDimensions）")
                    .define("other_dimensions", DEFAULTS.otherDimensions());
            builder.pop();
        }

        public static Values values() {
            Values override = testOverride;
            if (override != null) {
                return override;
            }
            if (maxHealth == null) {
                return DEFAULTS;
            }
            return new Values(ECConfig.get(maxHealth), ECConfig.get(maxDamagePerHit), ECConfig.get(orbitalMaxDamage),
                    ECConfig.get(cloneMaxAttackDamage), ECConfig.get(maxClones), ECConfig.get(maxArmorDestroyers), ECConfig.get(maxDividers),
                    ECConfig.get(escapeRange), ECConfig.get(abandonTicks), ECConfig.get(otherDimensions));
        }

        /** GameTest 用：整套换成给定的数值，null = 回到配置。同一段同步代码里设、测、置回 */
        public static void setTestOverrides(@Nullable Values values) {
            testOverride = values;
        }
    }
}
