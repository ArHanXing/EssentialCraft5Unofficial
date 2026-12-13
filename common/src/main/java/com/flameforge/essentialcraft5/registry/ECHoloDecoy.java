package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.entity.HoloDecoyEntity;
import com.flameforge.essentialcraft5.item.HoloDecoyProjectorItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import org.jetbrains.annotations.Nullable;

// 原作没有这件东西。骗不了的敌对生物进实体标签 decoy_immune，默认只有监守者：
// 它是瞎的，靠气味和振动找人，看不见投影；整合包可以往里加。
public final class ECHoloDecoy {

    // 不存盘：每次只活几秒；不能 /summon：没有主人的诱饵什么都不做。
    // 只骗 16 格内的怪，追踪 4 区块够用；同步间隔照原版盔甲架这类不动的活体。
    public static final DeferredHolder<EntityType<?>, EntityType<HoloDecoyEntity>> HOLO_DECOY = ECEntities.register("holo_decoy",
            EntityType.Builder.<HoloDecoyEntity>of(HoloDecoyEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F).fireImmune().noSave().noSummon().clientTrackingRange(4).updateInterval(3));

    public static final DeferredItem<HoloDecoyProjectorItem> HOLO_DECOY_PROJECTOR = ECItems.register("holo_decoy_projector",
            () -> new HoloDecoyProjectorItem(new Item.Properties().stacksTo(1)), ItemSpec.handheld("item/tools/holo_decoy_projector"));

    public static final TagKey<EntityType<?>> DECOY_IMMUNE = TagKey.create(Registries.ENTITY_TYPE, EssentialCraft5.id("decoy_immune"));

    public static final ResourceLocation ADVANCEMENT_DECOY = EssentialCraft5.id("guide/hologram/decoy");
    public static final String ADVANCEMENT_DECOY_CRITERION = "awarded_by_code";

    private ECHoloDecoy() {
    }

    public static void init() {
        ECEntities.attributes(HOLO_DECOY, HoloDecoyEntity::createAttributes);
        ECConfig.general(Config::define);
    }

    // GameTest 用 setTestOverrides 整套换掉，不许用 ConfigValue.set：服务端配置自动存盘、文件监视器后台重读会冲掉刚设的值；
    // 只在同一段同步代码里设、测、置回 null。
    public static final class Config {

        public record Values(int mruPerUse, int cooldownTicks, int lifetimeTicks, int radius, int maxRange, int bossTicks) {
        }

        public static final Values DEFAULTS = new Values(5000, 600, 160, 16, 8, 60);

        private static ModConfigSpec.IntValue mruPerUse;
        private static ModConfigSpec.IntValue cooldownTicks;
        private static ModConfigSpec.IntValue lifetimeTicks;
        private static ModConfigSpec.IntValue radius;
        private static ModConfigSpec.IntValue maxRange;
        private static ModConfigSpec.IntValue bossTicks;
        @Nullable
        private static volatile Values testOverride;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.comment("Holographic Decoy Projector.", "全息诱饵投影仪").push("holo_decoy");
            mruPerUse = builder.comment("MRU spent per decoy (taken from MRU storages you carry first, then from the projector itself; "
                                    + "the projector holds 20000). Spent only when the decoy appears.",
                            "每投一个诱饵花多少 MRU（先扣身上的储存物品，凑不够再扣投影仪自己存的；投影仪最多存 20000）。诱饵出来了才扣")
                    .defineInRange("mru_per_use", DEFAULTS.mruPerUse(), 0, 1_000_000);
            cooldownTicks = builder.comment("Cooldown after each decoy, in ticks (20 = 1 second), shared by all projectors and kept across relogs. 0 = no cooldown.",
                            "每投一次的冷却（刻，20 = 1 秒），所有投影仪共用，退出重进不清；0 = 没有冷却")
                    .defineInRange("cooldown_ticks", DEFAULTS.cooldownTicks(), 0, 72000);
            lifetimeTicks = builder.comment("How long a decoy lasts, in ticks.", "诱饵存在多少刻")
                    .defineInRange("lifetime_ticks", DEFAULTS.lifetimeTicks(), 20, 6000);
            radius = builder.comment("Hostile mobs within this many blocks of the decoy that are after you (or a teammate) turn on the decoy.",
                            "诱饵周围多少格内、正盯着你（或同队玩家）的敌对生物会改去打诱饵")
                    .defineInRange("radius", DEFAULTS.radius(), 1, 32);
            maxRange = builder.comment("Farthest distance, in blocks, the decoy can be projected in front of you.", "诱饵最远投到准星前多少格")
                    .defineInRange("max_range", DEFAULTS.maxRange(), 1, 16);
            bossTicks = builder.comment("Bosses (#forge:bosses) only fall for decoys for this many ticks; then no one's decoy fools that boss again until max(cooldown_ticks, boss_ticks) ticks after it was first fooled. 0 = bosses ignore decoys.",
                            "Boss（#forge:bosses）最多被骗多少刻；从它上当算起 max(cooldown_ticks, boss_ticks) 刻内谁的诱饵都不再骗它；0 = Boss 不上当")
                    .defineInRange("boss_ticks", DEFAULTS.bossTicks(), 0, 6000);
            builder.pop();
        }

        public static Values values() {
            Values override = testOverride;
            if (override != null) {
                return override;
            }
            if (mruPerUse == null) {
                return DEFAULTS;
            }
            return new Values(ECConfig.get(mruPerUse), ECConfig.get(cooldownTicks), ECConfig.get(lifetimeTicks), ECConfig.get(radius),
                    ECConfig.get(maxRange), ECConfig.get(bossTicks));
        }

        /** GameTest 用：整套换成给定的数值，null = 回到配置。同一段同步代码里设、测、置回 */
        public static void setTestOverrides(@Nullable Values values) {
            testOverride = values;
        }
    }
}
