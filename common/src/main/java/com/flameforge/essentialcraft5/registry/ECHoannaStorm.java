package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.entity.LeyStarfallEntity;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;

// 风暴的掷骰、时长、落晶、露天辐射在 hoanna/event/LeyStorm 和 HoannaEvents，配置挂在 general.hoanna_events 下
public final class ECHoannaStorm {

    // 下落两端各自算，位置包只做校正，所以 10 刻同步一次就够
    public static final DeferredHolder<EntityType<?>, EntityType<LeyStarfallEntity>> LEY_STARFALL = ECEntities.register("ley_starfall",
            EntityType.Builder.<LeyStarfallEntity>of(LeyStarfallEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).noSave().fireImmune().clientTrackingRange(4).updateInterval(10));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEY_STORM_START = ECSounds.register("sound.ley_storm.start");
    public static final DeferredHolder<SoundEvent, SoundEvent> LEY_STORM_END = ECSounds.register("sound.ley_storm.end");
    /** 落点在 12~40 格外，按原版随距离衰减（16 格）就听不见了 */
    public static final DeferredHolder<SoundEvent, SoundEvent> STARFALL_SPAWN = ECSounds.register("sound.ley_starfall.spawn", 48F);
    public static final DeferredHolder<SoundEvent, SoundEvent> STARFALL_COLLECT = ECSounds.register("sound.ley_starfall.collect");

    private ECHoannaStorm() {
    }

    public static void init() {
    }
}
