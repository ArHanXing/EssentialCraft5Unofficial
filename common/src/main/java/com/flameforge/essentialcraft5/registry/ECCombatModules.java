package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.effect.ArmorShredEffect;
import com.flameforge.essentialcraft5.item.module.ArmorModuleItem;
import com.flameforge.essentialcraft5.item.module.ArmorModules;
import com.flameforge.essentialcraft5.item.module.ModuleConfig;
import com.flameforge.essentialcraft5.item.module.ModuleType;
import com.flameforge.essentialcraft5.item.module.combat.AccumulatorEvents;
import com.flameforge.essentialcraft5.item.module.combat.PhaseAnchorEvents;
import com.flameforge.essentialcraft5.item.module.combat.ShredEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.RegistryObject;

// 累加器（胸甲）：打进受击无敌被吞掉的伤害记账，下一下真打实时并进去，默认最多翻一倍（max_ratio）。
// 削减（胸甲）：打实的每一下给目标叠一层 armor_shred，每级扣多少由这里的配置定。
// 相位锚（护腿或靴子，每秒耗电）：周围敌对生物、10 秒内互相交过手的玩家挂上「锚定」，瞬移和传送道具用不了。
// 三条都是 EC5 新增；接在 ECModules 后面 init，配置经 ModuleConfig.section 挂进模块平台那一节。
public final class ECCombatModules {

    // 不按秒耗电，记账、结算都不花 MRU
    public static final ModuleType ACCUMULATOR = ArmorModules.register(ModuleType.builder(EssentialCraft5.id("accumulator_module"))
            .parts(ArmorItem.Type.CHESTPLATE)
            .build());
    public static final ModuleType SHRED = ArmorModules.register(ModuleType.builder(EssentialCraft5.id("shred_module"))
            .parts(ArmorItem.Type.CHESTPLATE)
            .build());
    // 耗电由模块平台每秒统一扣
    public static final ModuleType PHASE_ANCHOR = ArmorModules.register(ModuleType.builder(EssentialCraft5.id("phase_anchor_module"))
            .parts(ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS)
            .mruPerSecond(() -> PhaseAnchorEvents.Config.values().mruPerSecond())
            .build());

    public static final RegistryObject<ArmorModuleItem> ACCUMULATOR_MODULE = ECItems.register("accumulator_module",
            () -> new ArmorModuleItem(ACCUMULATOR, new Item.Properties()), ItemSpec.generated("item/module/accumulator_module"));
    public static final RegistryObject<ArmorModuleItem> SHRED_MODULE = ECItems.register("shred_module",
            () -> new ArmorModuleItem(SHRED, new Item.Properties()), ItemSpec.generated("item/module/shred_module"));
    public static final RegistryObject<ArmorModuleItem> PHASE_ANCHOR_MODULE = ECItems.register("phase_anchor_module",
            () -> new ArmorModuleItem(PHASE_ANCHOR, new Item.Properties()), ItemSpec.generated("item/module/phase_anchor_module"));

    // 给整合包留口子，例如靠瞬移放招的首领
    public static final TagKey<EntityType<?>> ANCHOR_IMMUNE = TagKey.create(Registries.ENTITY_TYPE, EssentialCraft5.id("anchor_immune"));

    private static boolean initialized;

    private ECCombatModules() {
    }

    // 必须排在 ECModules.init() 之后。
    // 破甲效果每级扣的量改读削减的配置，谁加的破甲都按它算
    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        ModuleConfig.section(AccumulatorEvents.Config::define);
        ModuleConfig.section(ShredEvents.Config::define);
        ModuleConfig.section(PhaseAnchorEvents.Config::define);
        ArmorShredEffect.setPerLevel(() -> ShredEvents.Config.values().armorPerLevel(), () -> ShredEvents.Config.values().toughnessPerLevel());
    }
}
