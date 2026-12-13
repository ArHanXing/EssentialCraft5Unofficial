package com.flameforge.essentialcraft5.advancement;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

// 条件都可选：structure 是结构 id（不写 = 任何结构），min_radius 是触发时报的半径下限（线圈报射程，别的结构报 0）。
// 只在结构从没成形翻成成形的那一次调 triggerNearby，不是每次复查都调。
// 只对世界玩家列表里的玩家生效，GameTest 的 realPlayer 不在列表里，要直接调 trigger 测。
public final class StructureFormedTrigger extends SimpleCriterionTrigger<StructureFormedTrigger.Instance> {

    public static final ResourceLocation ID = EssentialCraft5.id("structure_formed");
    public static final StructureFormedTrigger INSTANCE = new StructureFormedTrigger();

    // 照富集仓的 16 格
    public static final double TRIGGER_RANGE = 16D;

    private StructureFormedTrigger() {
    }

    @Override
    public Codec<Instance> codec() {
        return Instance.CODEC;
    }

    public void trigger(ServerPlayer player, ResourceLocation structure, int radius) {
        trigger(player, instance -> instance.matches(structure, radius));
    }

    public static void triggerNearby(ServerLevel level, BlockPos pos, ResourceLocation structure, int radius) {
        for (ServerPlayer player : playersWithin(level.players(), Vec3.atCenterOf(pos), TRIGGER_RANGE)) {
            INSTANCE.trigger(player, structure, radius);
        }
    }

    // 旁观者也算：成形时在旁边看着就算见过
    public static List<ServerPlayer> playersWithin(Collection<? extends ServerPlayer> candidates, Vec3 center, double range) {
        List<ServerPlayer> result = new ArrayList<>();
        double rangeSqr = range * range;
        for (ServerPlayer player : candidates) {
            if (player.isAlive() && player.distanceToSqr(center) <= rangeSqr) {
                result.add(player);
            }
        }
        return result;
    }

    /** 名字带前缀：同包里别的类的同名监听会和它撞名、静默失效 */
    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class TriggerRegistration {
        private TriggerRegistration() {
        }

        @SubscribeEvent
        public static void registerStructureFormedTrigger(RegisterEvent event) {
            event.register(Registries.TRIGGER_TYPE, ID, () -> INSTANCE);
        }
    }

    public static final class Instance implements SimpleCriterionTrigger.SimpleInstance {
        public static final Codec<Instance> CODEC = RecordCodecBuilder.create(i -> i.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Instance::player),
                ResourceLocation.CODEC.optionalFieldOf("structure").forGetter(x -> Optional.ofNullable(x.structure)),
                Codec.INT.optionalFieldOf("min_radius", 0).forGetter(Instance::minRadius)
        ).apply(i, (player, structure, minRadius) -> new Instance(player, structure.orElse(null), minRadius)));

        private final Optional<ContextAwarePredicate> player;
        @Nullable
        private final ResourceLocation structure;
        private final int minRadius;

        public Instance(Optional<ContextAwarePredicate> player, @Nullable ResourceLocation structure, int minRadius) {
            this.player = player;
            this.structure = structure;
            this.minRadius = minRadius;
        }

        public static Instance of(@Nullable ResourceLocation structure, int minRadius) {
            return new Instance(Optional.empty(), structure, minRadius);
        }

        @Override
        public Optional<ContextAwarePredicate> player() {
            return player;
        }

        public boolean matches(ResourceLocation formed, int radius) {
            return (structure == null || structure.equals(formed)) && radius >= minRadius;
        }

        @Nullable
        public ResourceLocation structure() {
            return structure;
        }

        public int minRadius() {
            return minRadius;
        }
    }
}
