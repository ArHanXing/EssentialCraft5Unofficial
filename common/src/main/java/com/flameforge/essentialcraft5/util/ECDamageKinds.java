package com.flameforge.essentialcraft5.util;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.bauble.BaubleEffects;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

// 虚空套装有电时只挡物理伤害。顺序：bypasses_invulnerability 不算；not_physical / physical 标签（默认空，黑名单优先）；
// 魔法不算（召唤物替主人挥砍、配置例外除外）；火、爆炸、闪电、冰冻不算；剩下的要有东西打过来（近战、弹射物）才算。
// 按命名空间整体算魔法：法术模组各定义一种伤害类型，message_id 大多不带 magic，也不全挂 neoforge:is_magic。
// 两端都能调：只看伤害源、标签和 SERVER 配置。
public final class ECDamageKinds {

    // 1.20.1 上是社区约定的 forge:is_magic，数据文件跟着挪到了 neoforge 命名空间，字段名没改
    public static final TagKey<DamageType> FORGE_IS_MAGIC =
            TagKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath("neoforge", "is_magic"));

    private ECDamageKinds() {
    }

    // 配置没加载时两张表都当空的；GameTest 用 setTestOverrides，不碰真配置
    public static final class Config {

        // 核对过伤害源结构的 5 个法术模组
        public static final List<String> DEFAULT_MAGIC_NAMESPACES =
                List.of("irons_spellbooks", "gtbcs_geomancy_plus", "goety", "ars_nouveau", "sweetmagic");
        // 挂在法术模组命名空间下、其实是物理伤害的几种
        public static final List<String> DEFAULT_MAGIC_EXCEPTIONS =
                List.of("goety:summon", "goety:sword", "goety:loot_explode", "goety:loot_explode_owned", "goety:dismissed");

        @Nullable
        private static ModConfigSpec.ConfigValue<List<? extends String>> magicNamespaces;
        @Nullable
        private static ModConfigSpec.ConfigValue<List<? extends String>> magicExceptions;

        record Parsed(List<? extends String> namespaceSource, List<? extends String> exceptionSource,
                      Set<String> namespaces, Set<ResourceLocation> exceptions) {
        }

        private static final Parsed EMPTY = new Parsed(List.of(), List.of(), Set.of(), Set.of());
        @Nullable
        private static volatile Parsed parsed;
        @Nullable
        private static volatile Parsed testOverride;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.comment("Damage classification: which damage counts as magic (magic is not physical; Void Armor only blocks physical damage).",
                    "伤害分类：哪些伤害算魔法（魔法不算物理伤害；虚空套装只挡物理伤害）").push("damage_kinds");
            magicNamespaces = builder.comment(
                            "Every damage type whose id is in one of these namespaces counts as magic (spell mods define one damage type per spell,",
                            "most without 'magic' in the message id). Mods listed here but not installed have no effect.",
                            "伤害类型 id 的命名空间在这里的一律算魔法（法术模组每种法术各定义一个伤害类型，message_id 大多不带 magic）。没装的模组写在这里没有影响")
                    .defineListAllowEmpty("magic_namespaces", DEFAULT_MAGIC_NAMESPACES, o -> o instanceof String s && !s.isBlank());
            magicExceptions = builder.comment(
                            "Damage type ids that never count as magic, even inside a namespace above (e.g. a summon's melee swing or a scythe slash).",
                            "They fall through to the other rules (fire / explosion / melee / projectile).",
                            "这些伤害类型 id 一律不算魔法，在上面的命名空间里也不算（例：召唤物挥砍、镰刀斩击），接着按火 / 爆炸 / 近战 / 弹射物判")
                    .defineListAllowEmpty("magic_exceptions", DEFAULT_MAGIC_EXCEPTIONS, o -> o instanceof String s && ResourceLocation.tryParse(s) != null);
            builder.pop();
        }

        static Parsed current() {
            Parsed override = testOverride;
            if (override != null) {
                return override;
            }
            ModConfigSpec spec = ECConfig.spec();
            ModConfigSpec.ConfigValue<List<? extends String>> namespaceValue = magicNamespaces;
            ModConfigSpec.ConfigValue<List<? extends String>> exceptionValue = magicExceptions;
            if (namespaceValue == null || exceptionValue == null || spec == null || !spec.isLoaded()) {
                return EMPTY;
            }
            List<? extends String> namespaces = namespaceValue.get();
            List<? extends String> exceptions = exceptionValue.get();
            Parsed known = parsed;
            if (known != null && known.namespaceSource() == namespaces && known.exceptionSource() == exceptions) {
                return known;
            }
            Parsed fresh = parse(namespaces, exceptions);
            parsed = fresh;
            return fresh;
        }

        private static Parsed parse(List<? extends String> namespaces, List<? extends String> exceptions) {
            Set<String> ns = new HashSet<>();
            for (String s : namespaces) {
                if (s != null && !s.isBlank()) {
                    ns.add(s.trim().toLowerCase(Locale.ROOT));
                }
            }
            Set<ResourceLocation> ex = new HashSet<>();
            for (String s : exceptions) {
                ResourceLocation id = s == null ? null : ResourceLocation.tryParse(s.trim());
                if (id != null) {
                    ex.add(id);
                }
            }
            return new Parsed(namespaces, exceptions, Set.copyOf(ns), Set.copyOf(ex));
        }

        // 同一段同步代码里设、测、置回。
        // 不用 ConfigValue.set：服务端配置会自动存盘，文件监视器重读时会把测试刚设的值冲掉。
        public static void setTestOverrides(@Nullable List<String> namespaces, @Nullable List<String> exceptions) {
            testOverride = namespaces == null && exceptions == null ? null
                    : parse(namespaces == null ? List.of() : namespaces, exceptions == null ? List.of() : exceptions);
        }
    }

    public static boolean isPhysical(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        if (source.is(ECDamageTypes.NOT_PHYSICAL)) {
            return false;
        }
        if (source.is(ECDamageTypes.PHYSICAL)) {
            return true;
        }
        if (isMagic(source) || isElemental(source)) {
            return false;
        }
        return isMelee(source) || isProjectile(source);
    }

    public static boolean isMagic(DamageSource source) {
        if (isMinionMelee(source)) {
            return false;
        }
        Config.Parsed config = Config.current();
        ResourceLocation id = typeId(source);
        if (id != null && config.exceptions().contains(id)) {
            return false;
        }
        if (source.getMsgId().toLowerCase(Locale.ROOT).contains("magic")
                || source.is(DamageTypeTags.WITCH_RESISTANT_TO)
                || source.is(FORGE_IS_MAGIC)) {
            return true;
        }
        return id != null && config.namespaces().contains(id.getNamespace());
    }

    // 没装的模组的伤害类型造不出伤害源，GameTest 核对默认表只能按 id 问
    public static boolean isMagicById(ResourceLocation id) {
        Config.Parsed config = Config.current();
        return !config.exceptions().contains(id) && config.namespaces().contains(id.getNamespace());
    }

    @Nullable
    private static ResourceLocation typeId(DamageSource source) {
        Optional<ResourceKey<DamageType>> key = source.typeHolder().unwrapKey();
        return key.map(ResourceKey::location).orElse(null);
    }

    public static boolean isElemental(DamageSource source) {
        return source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_EXPLOSION)
                || source.is(DamageTypeTags.IS_LIGHTNING) || source.is(DamageTypeTags.IS_FREEZING);
    }

    public static boolean isMelee(DamageSource source) {
        return source.getDirectEntity() instanceof LivingEntity;
    }

    public static boolean isProjectile(DamageSource source) {
        return source.is(DamageTypeTags.IS_PROJECTILE) || source.getDirectEntity() instanceof Projectile;
    }

    // σ 的反弹和普通近战是同一个伤害类型，只能靠饰品反伤作用域认（BaubleEffects.asReflectDamage）；
    // 作用域是同步的，只能在伤害事件发生的当时问。
    public static boolean isReflected(DamageSource source) {
        return source.is(DamageTypes.THORNS) || source.is(ECDamageTypes.REFLECTED) || BaubleEffects.isReflectDamage();
    }

    private static boolean isMinionMelee(DamageSource source) {
        Entity direct = source.getDirectEntity();
        Entity owner = source.getEntity();
        return direct instanceof LivingEntity && owner != null && owner != direct;
    }
}
