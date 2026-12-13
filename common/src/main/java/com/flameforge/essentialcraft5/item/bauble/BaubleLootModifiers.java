package com.flameforge.essentialcraft5.item.bauble;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.util.ECProtection;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.bus.api.SubscribeEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.jetbrains.annotations.NotNull;

// 新版没有 HarvestDropsEvent，ο、τ 都改成全局战利品修改器；条件都在代码里判断，JSON 的 conditions 留空。
// 登记表 data/neoforge/loot_modifiers/global_loot_modifiers.json 全模组只有这一份，别的模块加修改器往 entries 里追加。
public final class BaubleLootModifiers {

    public static final ResourceLocation OMICRON_ID = EssentialCraft5.id("omicron_amulet");
    public static final ResourceLocation TAU_ID = EssentialCraft5.id("tau_ring");

    private BaubleLootModifiers() {
    }

    public static final class OmicronModifier extends LootModifier {
        public static final MapCodec<OmicronModifier> CODEC = RecordCodecBuilder.mapCodec(inst -> codecStart(inst).apply(inst, OmicronModifier::new));

        public OmicronModifier(LootItemCondition[] conditions) {
            super(conditions);
        }

        @Override
        protected @NotNull ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
            // 带 block_entity 的掉落原样还回来（陶罐的陶片），代价是营火掉的木炭也不再 +1
            if (ECProtection.isGuardedBreak() || context.hasParam(LootContextParams.BLOCK_ENTITY)) {
                return generatedLoot;
            }
            Entity entity = context.getParamOrNull(LootContextParams.THIS_ENTITY);
            Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
            BlockState state = context.getParamOrNull(LootContextParams.BLOCK_STATE);
            if (state != null && origin != null && entity instanceof Player player && SpecialBaubleItem.isWearer(player)) {
                BaubleEffects.omicronBonus(player, BlockPos.containing(origin), state, generatedLoot);
            }
            return generatedLoot;
        }

        @Override
        public MapCodec<? extends IGlobalLootModifier> codec() {
            return CODEC;
        }
    }

    public static final class TauModifier extends LootModifier {
        public static final MapCodec<TauModifier> CODEC = RecordCodecBuilder.mapCodec(inst -> codecStart(inst).apply(inst, TauModifier::new));

        public TauModifier(LootItemCondition[] conditions) {
            super(conditions);
        }

        @Override
        protected @NotNull ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
            Entity victim = context.getParamOrNull(LootContextParams.THIS_ENTITY);
            Entity killer = context.getParamOrNull(LootContextParams.ATTACKING_ENTITY);
            if (context.hasParam(LootContextParams.DAMAGE_SOURCE) && victim != null && !(victim instanceof Player)
                    && killer instanceof Player player && SpecialBaubleItem.isWearer(player)) {
                BaubleEffects.tauBonus(player, victim, generatedLoot, context.getRandom());
            }
            return generatedLoot;
        }

        @Override
        public MapCodec<? extends IGlobalLootModifier> codec() {
            return CODEC;
        }
    }

    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class BaubleLootRegistration {

        private BaubleLootRegistration() {
        }

        @SubscribeEvent
        public static void registerBaubleLootModifiers(RegisterEvent event) {
            event.register(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, helper -> {
                helper.register(OMICRON_ID, OmicronModifier.CODEC);
                helper.register(TAU_ID, TauModifier.CODEC);
            });
        }
    }
}
