package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.command.ECCommands;
import com.flameforge.essentialcraft5.command.HoannaHazardsCommands;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.effect.RadiationEffect;
import com.flameforge.essentialcraft5.entity.PoisonFumeEntity;
import com.flameforge.essentialcraft5.hoanna.FumeSpawns;
import com.flameforge.essentialcraft5.hoanna.HoannaHazardsConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

// 辐射图标从原作 textures/special/potions.png 的 (4, 2) 格切出。
// 毒雾的自然生成不进静态刷怪表，由 hoanna/FumeSpawns 在毒雾事件期间加进海纳尔的刷怪表。
public final class ECHoannaHazards {

    /** 原作 new PotionRadiation(true, 0x660066) */
    public static final DeferredHolder<MobEffect, RadiationEffect> RADIATION = ECEffects.register("radiation", RadiationEffect::new);

    // 原作是 EntityMob，所以占怪物上限；飘得很慢（≤ 0.1 格 / 刻），追踪 4 区块、5 刻同步一次，客户端插值就够了
    public static final DeferredHolder<EntityType<?>, EntityType<PoisonFumeEntity>> POISON_FUME = ECEntities.register("poison_fume",
            EntityType.Builder.<PoisonFumeEntity>of(PoisonFumeEntity::new, MobCategory.MONSTER)
                    .sized(0.6F, 0.6F).fireImmune().clientTrackingRange(4).updateInterval(5));

    /** 蛋壳暗橄榄、斑点病态黄绿（毒雾的颜色） */
    public static final int SPAWN_EGG_BACKGROUND = 0x6E7F3A;
    public static final int SPAWN_EGG_HIGHLIGHT = 0xB8C86A;
    public static final DeferredItem<ECEntities.SpawnEgg> POISON_FUME_SPAWN_EGG =
            ECEntities.spawnEgg("poison_fume_spawn_egg", POISON_FUME, SPAWN_EGG_BACKGROUND, SPAWN_EGG_HIGHLIGHT);

    public static final ResourceLocation GUIDE_RADIATION = EssentialCraft5.id("guide/hoanna/radiation");

    private ECHoannaHazards() {
    }

    public static void init() {
        ECConfig.general(HoannaHazardsConfig::define);
        ECEntities.attributes(POISON_FUME, PoisonFumeEntity::createAttributes);
        ECEntities.spawnPlacement(POISON_FUME, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, FumeSpawns::checkSpawn);
        ECCommands.addSubcommand(HoannaHazardsCommands::buildEvent);
        ECCommands.addPlayerSubcommand(HoannaHazardsCommands::buildRadiation);
    }
}
