package com.flameforge.essentialcraft5.advancement;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.DeserializationContext;
import net.minecraft.advancements.critereon.SerializationContext;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

// 条件都可选：structure 是结构 id（不写 = 任何结构），min_radius 是触发时报的半径下限（线圈报射程，别的结构报 0）。
// 只在结构从没成形翻成成形的那一次调 triggerNearby，不是每次复查都调。
// 只对世界玩家列表里的玩家生效，GameTest 的 realPlayer 不在列表里，要直接调 trigger 测。
// 在 FMLCommonSetupEvent 的主线程任务里登记：模组构造阶段多个模组并行，CriteriaTriggers 的表是普通 HashMap。
public final class StructureFormedTrigger extends SimpleCriterionTrigger<StructureFormedTrigger.Instance> {

    public static final ResourceLocation ID = EssentialCraft5.id("structure_formed");
    public static final StructureFormedTrigger INSTANCE = new StructureFormedTrigger();

    // 照富集仓的 16 格
    public static final double TRIGGER_RANGE = 16D;

    private StructureFormedTrigger() {
    }

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    protected Instance createInstance(JsonObject json, ContextAwarePredicate player, DeserializationContext context) {
        ResourceLocation structure = null;
        if (json.has("structure")) {
            String raw = GsonHelper.getAsString(json, "structure");
            structure = ResourceLocation.tryParse(raw);
            if (structure == null) {
                throw new JsonParseException("structure_formed: 结构 id 不合法：" + raw);
            }
        }
        int minRadius = GsonHelper.getAsInt(json, "min_radius", 0);
        return new Instance(player, structure, minRadius);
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

    // 类名带前缀：同包里别的 Registration.commonSetup 会和它撞名、静默失效
    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class TriggerRegistration {
        private TriggerRegistration() {
        }

        @SubscribeEvent
        public static void registerStructureFormedTrigger(FMLCommonSetupEvent event) {
            event.enqueueWork(() -> CriteriaTriggers.register(INSTANCE));
        }
    }

    public static final class Instance extends AbstractCriterionTriggerInstance {
        @Nullable
        private final ResourceLocation structure;
        private final int minRadius;

        public Instance(ContextAwarePredicate player, @Nullable ResourceLocation structure, int minRadius) {
            super(ID, player);
            this.structure = structure;
            this.minRadius = minRadius;
        }

        public static Instance of(@Nullable ResourceLocation structure, int minRadius) {
            return new Instance(ContextAwarePredicate.ANY, structure, minRadius);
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

        @Override
        public JsonObject serializeToJson(SerializationContext context) {
            JsonObject json = super.serializeToJson(context);
            if (structure != null) {
                json.addProperty("structure", structure.toString());
            }
            if (minRadius != 0) {
                json.addProperty("min_radius", minRadius);
            }
            return json;
        }
    }
}
