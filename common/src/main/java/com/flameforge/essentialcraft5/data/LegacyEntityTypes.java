package com.flameforge.essentialcraft5.data;

import java.util.List;

/**
 * 本模组全部实体 id，登记进存档升级器（mixin/legacy/V1460Mixin）。升级器建表时注册表还没好，只能写死；
 * 加了实体要同步加在这里，GameTest LegacyMigrationTests 核对它和注册表一一对应。
 */
public final class LegacyEntityTypes {

    public static final List<String> IDS = List.of(
            "essentialcraft5:abyss_tyrant",
            "essentialcraft5:abyssal_eel",
            "essentialcraft5:armor_destroyer",
            "essentialcraft5:calamity_heart",
            "essentialcraft5:calamity_pillar",
            "essentialcraft5:calamity_rubble",
            "essentialcraft5:catacomb_revenant",
            "essentialcraft5:chaos_aberrant",
            "essentialcraft5:chaos_larva",
            "essentialcraft5:demon",
            "essentialcraft5:disorder_pillar",
            "essentialcraft5:divider_field",
            "essentialcraft5:divider_projectile",
            "essentialcraft5:elemental_wisp",
            "essentialcraft5:ember_spirit",
            "essentialcraft5:ember_spirit_bolt",
            "essentialcraft5:frostbitten",
            "essentialcraft5:hoanna_scavenger",
            "essentialcraft5:holo_decoy",
            "essentialcraft5:hologram",
            "essentialcraft5:imp_ember_bolt",
            "essentialcraft5:inquisitorium_patroller",
            "essentialcraft5:inquisitorium_sentinel",
            "essentialcraft5:ley_starfall",
            "essentialcraft5:mana_prism",
            "essentialcraft5:matrix_echo",
            "essentialcraft5:matrix_shade",
            "essentialcraft5:matrix_wraith",
            "essentialcraft5:mind_spike",
            "essentialcraft5:mru_arrow",
            "essentialcraft5:mru_golem",
            "essentialcraft5:mru_presence",
            "essentialcraft5:nether_imp",
            "essentialcraft5:orbital_strike",
            "essentialcraft5:patroller_destroyer",
            "essentialcraft5:player_clone",
            "essentialcraft5:poison_fume",
            "essentialcraft5:revenant_blade",
            "essentialcraft5:sentry_turret",
            "essentialcraft5:shade_mirror",
            "essentialcraft5:storm_gust",
            "essentialcraft5:town_sentry",
            "essentialcraft5:void_stalker",
            "essentialcraft5:wind_mage",
            "essentialcraft5:wisp_bolt");

    private LegacyEntityTypes() {
    }
}
