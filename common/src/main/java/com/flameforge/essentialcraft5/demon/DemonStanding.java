package com.flameforge.essentialcraft5.demon;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.command.DemonStandingCommands;
import com.flameforge.essentialcraft5.command.ECCommands;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.player.GuideMigration;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.ForgeConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

// 只有召唤者（和创造模式玩家）能交易，声望只能靠自己召、自己交，每笔要真的交出物品。
// enabled 关掉时照样记数，只是各档都不起作用、成交也不发提示。
public final class DemonStanding {

    // _8 补给有阿克罗尼特的老存档，_40 补给做出过宅男套装的
    public static final String LEGACY_FLOOR_PREFIX = EssentialCraft5.MODID + ":demon_standing_floor_";
    public static final int[] LEGACY_FLOORS = {8, 40};

    @Nullable
    private static Boolean testEnabled;

    private DemonStanding() {
    }

    // tier() 按先后挑最后一个够的，档要从低到高排
    public enum Tier {
        NONE, REGULAR, PATRON, BLOOD,
        OATH;

        public int threshold() {
            return switch (this) {
                case NONE -> 0;
                case REGULAR -> Config.regular();
                case PATRON -> Config.patron();
                case BLOOD -> Config.blood();
                case OATH -> Config.oath();
            };
        }

        public String key() {
            return "gui.essentialcraft5.demon_standing.tier." + name().toLowerCase(Locale.ROOT);
        }

        public String perkKey() {
            return "gui.essentialcraft5.demon_standing.perk." + name().toLowerCase(Locale.ROOT);
        }
    }

    public static void init() {
        for (int floor : LEGACY_FLOORS) {
            GuideMigration.registerAction(LEGACY_FLOOR_PREFIX + floor, player -> raiseTo(player, floor));
        }
        ECCommands.addPlayerSubcommand(DemonStandingCommands::build);
    }

    public static int get(@Nullable Player player) {
        if (player == null) {
            return 0;
        }
        IPlayerData data = player.getCapability(ECCapabilities.PLAYER_DATA).orElse(null);
        return data == null ? 0 : data.getDemonStanding();
    }

    public static boolean enabled() {
        Boolean override = testEnabled;
        return override != null ? override : Config.enabled();
    }

    public static boolean atLeast(int standing, Tier tier) {
        if (tier == Tier.NONE) {
            return true;
        }
        return enabled() && standing >= tier.threshold();
    }

    public static boolean atLeast(@Nullable Player player, Tier tier) {
        return atLeast(get(player), tier);
    }

    public static Tier tier(int standing) {
        Tier best = Tier.NONE;
        for (Tier tier : Tier.values()) {
            if (tier != Tier.NONE && atLeast(standing, tier)) {
                best = tier;
            }
        }
        return best;
    }

    // 契主的经验按成交前的声望给，到档的那一笔还不给
    public static int recordTrade(ServerPlayer player) {
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null) {
            return 0;
        }
        int before = Math.max(0, data.getDemonStanding());
        int xp = atLeast(before, Tier.PATRON) ? Math.max(0, Config.patronXp()) : 0;
        if (xp > 0) {
            player.giveExperiencePoints(xp);
        }
        int after = before == Integer.MAX_VALUE ? before : before + 1;
        data.setDemonStanding(after);
        if (!enabled()) {
            return after;
        }
        MutableComponent line = fullLabel(after);
        if (xp > 0) {
            line.append(Component.translatable("message.essentialcraft5.demon_standing.patron_xp", xp));
        }
        player.displayClientMessage(line.withStyle(ChatFormatting.GOLD), true);
        for (Tier tier : Tier.values()) {
            if (tier != Tier.NONE && !atLeast(before, tier) && atLeast(after, tier)) {
                player.displayClientMessage(Component.translatable("message.essentialcraft5.demon_standing.reached",
                                Component.translatable(tier.key()), tier.threshold(), perk(tier))
                        .withStyle(ChatFormatting.GOLD), false);
            }
        }
        return after;
    }

    // 交易界面标题行用的短说法：英文只写 Renown，写全称会撞上左边的恶魔名字；别处用 fullLabel
    public static MutableComponent label(int standing) {
        Tier tier = tier(standing);
        return tier == Tier.NONE
                ? Component.translatable("gui.essentialcraft5.demon_standing.value", standing)
                : Component.translatable("gui.essentialcraft5.demon_standing.value_tier", standing, Component.translatable(tier.key()));
    }

    public static MutableComponent fullLabel(int standing) {
        Tier tier = tier(standing);
        return tier == Tier.NONE
                ? Component.translatable("gui.essentialcraft5.demon_standing.value_full", standing)
                : Component.translatable("gui.essentialcraft5.demon_standing.value_full_tier", standing, Component.translatable(tier.key()));
    }

    public static Component perk(Tier tier) {
        return switch (tier) {
            case PATRON -> Component.translatable(tier.perkKey(), Config.patronXp());
            case OATH -> Component.translatable(tier.perkKey(), Config.oathCost());
            default -> Component.translatable(tier.perkKey());
        };
    }

    public static void raiseTo(Player player, int floor) {
        IPlayerData data = PlayerDataEvents.get(player);
        if (data != null && data.getDemonStanding() < floor) {
            data.setDemonStanding(floor);
        }
    }

    // 同一段同步代码里设、测、置回
    public static void setTestEnabledOverride(@Nullable Boolean enabled) {
        testEnabled = enabled;
    }

    public static final class Config {

        public static ForgeConfigSpec.BooleanValue enabled;
        public static ForgeConfigSpec.IntValue regular;
        public static ForgeConfigSpec.IntValue patron;
        public static ForgeConfigSpec.IntValue blood;
        public static ForgeConfigSpec.IntValue oath;
        public static ForgeConfigSpec.DoubleValue premiumMultiplier;
        public static ForgeConfigSpec.IntValue patronXp;
        public static ForgeConfigSpec.IntValue oathCost;

        private Config() {
        }

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.comment("Demonic Renown: +1 for every finished trade with a demon.", "契约之誉：和恶魔每做成一笔交易 +1").push("standing");
            enabled = builder.comment("Demonic Renown on. When off, renown still counts up but no tier does anything.",
                            "Turning it off also stops oaths, so no Demon's Oath can be had and the Calamity Beacon (chapter 23) cannot be crafted:"
                                    + " turn off general.hoanna.portal_enabled as well, or give the beacon another recipe with a data pack.",
                            "契约之誉开关。关掉时照样记数，但各档都不起作用",
                            "关掉以后也立不了誓，拿不到恶魔之誓，第二十三章的天灾信标做不出来：要么一起关掉 general.hoanna.portal_enabled，要么用数据包给天灾信标换配方")
                    .define("enabled", true);
            regular = builder.comment("Renown for Regular: a summoned demon offers two asking prices and either one counts.",
                            "「熟客」要多少：召出的恶魔同时开两样要价，交哪样都算")
                    .defineInRange("regular", 8, 0, 100_000);
            patron = builder.comment("Renown for Patron: extra experience on every trade.", "「契主」要多少：每笔多给经验")
                    .defineInRange("patron", 20, 0, 100_000);
            blood = builder.comment("Renown for Blood Bargain: once per summon, a Captured Soul rerolls both asking prices.",
                            "「血契」要多少：每次召唤一次，交一个被俘灵魂重抽两样要价")
                    .defineInRange("blood", 40, 0, 100_000);
            oath = builder.comment("Renown for the Oath (sworn with Umbral Crystals for a Demon's Oath).", "「挚契」要多少（交影晶立誓换恶魔之誓）")
                    .defineInRange("oath", 70, 0, 100_000);
            premiumMultiplier = builder.comment("Count multiplier of the second, pricier asking price.", "第二样（贵价）要价的数量倍数")
                    .defineInRange("premium_multiplier", 1.5D, 1D, 10D);
            patronXp = builder.comment("Extra experience points per trade from Patron on.", "「契主」起每笔多给多少经验")
                    .defineInRange("patron_xp", 30, 0, 10_000);
            oathCost = builder.comment("Umbral Crystals handed over to swear the Oath.", "立誓要交几个影晶")
                    .defineInRange("oath_cost", 16, 1, 64);
            builder.pop();
        }

        public static boolean enabled() {
            return ECConfig.get(enabled);
        }

        public static int regular() {
            return ECConfig.get(regular);
        }

        public static int patron() {
            return ECConfig.get(patron);
        }

        public static int blood() {
            return ECConfig.get(blood);
        }

        public static int oath() {
            return ECConfig.get(oath);
        }

        public static double premiumMultiplier() {
            return ECConfig.get(premiumMultiplier);
        }

        public static int patronXp() {
            return ECConfig.get(patronXp);
        }

        public static int oathCost() {
            return ECConfig.get(oathCost);
        }
    }
}
