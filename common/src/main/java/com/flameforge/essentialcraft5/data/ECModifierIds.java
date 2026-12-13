package com.flameforge.essentialcraft5.data;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.resources.ResourceLocation;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 属性修饰的 id。1.20.1 用固定 UUID，1.21.1 换成 essentialcraft5:<名字>。
 * 已经写进存档的 id 不能再改：改了以后读档时旧的那层摘不掉，会和新挂的叠成两层。
 */
public final class ECModifierIds {

    public static final ResourceLocation HEAVY_HANDS_ATTACK_SPEED = id("heavy_hands_attack_speed");
    public static final ResourceLocation WEAK_GRIP_ATTACK_DAMAGE = id("weak_grip_attack_damage");
    public static final ResourceLocation LEADEN_LEGS_SPEED = id("leaden_legs_speed");

    public static final ResourceLocation PARANORMAL_LIGHTNESS_SPEED = id("paranormal_lightness_speed");
    public static final ResourceLocation ARMOR_SHRED_ARMOR = id("armor_shred/armor");
    public static final ResourceLocation ARMOR_SHRED_TOUGHNESS = id("armor_shred/toughness");
    public static final ResourceLocation XI_RADIATION = id("xi_radiation");
    public static final ResourceLocation COMPUTER_ARMOR_SWIM_SPEED = id("computer_armor/swim_speed");

    public static final ResourceLocation STORM_SORCERER_HEALTH = id("storm_sorcerer_health");
    public static final ResourceLocation STORM_SORCERER_ARMOR = id("storm_sorcerer_armor");
    public static final ResourceLocation MATRIX_SHADE_GRIP = id("matrix_shade_grip");
    public static final ResourceLocation ELITE_HEALTH = id("elite_health");
    public static final ResourceLocation ELITE_ATTACK = id("elite_attack");
    public static final ResourceLocation ELITE_ARMOR = id("elite_armor");
    public static final ResourceLocation ELITE_KNOCKBACK = id("elite_knockback");
    public static final ResourceLocation VOID_STALKER_PHASE_SPEED = id("void_stalker_phase_speed");
    public static final ResourceLocation CHAOS_ABERRANT_FRENZY_SPEED = id("chaos_aberrant_frenzy_speed");
    public static final ResourceLocation CHAOS_ABERRANT_QUAKE_ATTACK = id("chaos_aberrant_quake_attack");

    public static final ResourceLocation ATTUNEMENT_BLADE_ATTACK = id("attunement/blade_attack");
    public static final ResourceLocation GATLING_SLOW = id("gatling_slow");
    public static final ResourceLocation GATLING_SLOW_OFFHAND = id("gatling_slow_offhand");
    public static final ResourceLocation UTILITY_MODULE_STRIDE = id("utility_module_stride");
    public static final ResourceLocation WIND_SPRINT = id("wind_sprint");
    public static final ResourceLocation WIND_TAILWIND_SPEED = id("wind_tailwind_speed");
    public static final ResourceLocation WIND_TAILWIND_ATTACK = id("wind_tailwind_attack");

    /** 旧 UUID → 新 id。读旧档时升级器把认不出的 UUID 改成 minecraft:<uuid>，按这张表换回来 */
    public static final Map<String, ResourceLocation> LEGACY;

    static {
        Map<String, ResourceLocation> map = new LinkedHashMap<>();
        map.put("5d3f8a21-7c64-4e0b-9b1a-2f6c0e8d4a71", HEAVY_HANDS_ATTACK_SPEED);
        map.put("a84e1c09-3f27-4d5b-8e6a-1b9d7c2f0e53", WEAK_GRIP_ATTACK_DAMAGE);
        map.put("c2b7e5d4-9a18-4f63-a0c1-7e3d5b8f2a96", LEADEN_LEGS_SPEED);
        map.put("91aeaa56-376b-4498-935b-2f7f68070636", PARANORMAL_LIGHTNESS_SPEED);
        map.put("5b1e0c0d-13c1-4f6e-9a77-57c0a1e5f001", STORM_SORCERER_HEALTH);
        map.put("5b1e0c0d-13c1-4f6e-9a77-57c0a1e5f002", STORM_SORCERER_ARMOR);
        map.put("5b1e8c07-4d7a-4f2e-b0f3-13c4d0a1f001", MATRIX_SHADE_GRIP);
        map.put("7c1f6a52-2d3e-4b8a-9a1e-1e5c0d13c001", ELITE_HEALTH);
        map.put("7c1f6a52-2d3e-4b8a-9a1e-1e5c0d13c002", ELITE_ATTACK);
        map.put("7c1f6a52-2d3e-4b8a-9a1e-1e5c0d13c003", ELITE_ARMOR);
        map.put("7c1f6a52-2d3e-4b8a-9a1e-1e5c0d13c004", ELITE_KNOCKBACK);
        map.put("5d0b8c0e-6f8e-4a51-9c3a-2b13c0a3f001", VOID_STALKER_PHASE_SPEED);
        map.put("1f4d8c3e-7a52-4c0e-9d13-0d0a13d20001", CHAOS_ABERRANT_FRENZY_SPEED);
        map.put("1f4d8c3e-7a52-4c0e-9d13-0d0a13d20002", CHAOS_ABERRANT_QUAKE_ATTACK);
        map.put("5b1f3a0e-2c7d-4a61-9d1e-7a3c0e5f1b61", ATTUNEMENT_BLADE_ATTACK);
        map.put("7c5b3c1e-9a2d-4f61-8e0b-5d6a2f9c3e41", GATLING_SLOW);
        map.put("2e8f6d4a-51c7-4b93-a0d2-8c1b7e5f9a63", GATLING_SLOW_OFFHAND);
        map.put("6f1d3a52-9c7e-4b08-a3d1-5e2b7c904f16", UTILITY_MODULE_STRIDE);
        map.put("7a3e51c2-9d84-4f0b-b6e1-2c5d8f0a9e31", WIND_SPRINT);
        map.put("7a3e51c2-9d84-4f0b-b6e1-2c5d8f0a9e32", WIND_TAILWIND_SPEED);
        map.put("7a3e51c2-9d84-4f0b-b6e1-2c5d8f0a9e33", WIND_TAILWIND_ATTACK);
        // 这几个 1.20.1 是按名字派生的 UUID
        derived(map, "essentialcraft5:armor_shred/armor", ARMOR_SHRED_ARMOR);
        derived(map, "essentialcraft5:armor_shred/toughness", ARMOR_SHRED_TOUGHNESS);
        derived(map, "essentialcraft5:xi_radiation", XI_RADIATION);
        derived(map, "essentialcraft5:computer_armor/swim_speed", COMPUTER_ARMOR_SWIM_SPEED);
        LEGACY = Collections.unmodifiableMap(map);
    }

    private ECModifierIds() {
    }

    private static void derived(Map<String, ResourceLocation> map, String seed, ResourceLocation id) {
        map.put(UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8)).toString(), id);
    }

    /**
     * 同调加成按槽位各一个（1.20.1 是 ids(first) 派生的四个 UUID）。kind 用 health、move、attack_speed、
     * armor、toughness、knockback，slot 0~3 和原来的下标一致
     */
    public static ResourceLocation attunement(String kind, int slot) {
        return id("attunement/" + kind + "_" + slot);
    }

    /** 盔甲加成（1.20.1 由 "armor_bonus/<部位>/<属性>/<运算>" 派生 UUID），部位用 ArmorItem.Type.getName() */
    public static ResourceLocation armorBonus(String slot, String attributeAndOperation) {
        return id("armor_bonus/" + slot + "/" + sanitize(attributeAndOperation));
    }

    private static String sanitize(String path) {
        return path.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(EssentialCraft5.MODID, path);
    }
}
