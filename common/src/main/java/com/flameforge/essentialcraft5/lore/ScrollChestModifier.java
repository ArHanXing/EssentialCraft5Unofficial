package com.flameforge.essentialcraft5.lore;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.AncientScrollItem;
import com.flameforge.essentialcraft5.registry.ECScrolls;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// 上古遗迹一个世界没几座，前五卷光靠它要找很久，到海纳尔都还没读完；这几卷讲前期的事，放进普通箱子里早点拿到。
// 只看最外层那张表，被引用的不重复加；要有开箱的服务端玩家，只出他没有的卷，出了就记成掉给过他。
// Lootr 这类每人一份的箱子给每名玩家各掷一次、参数里带着开箱的人，照常按人判。
public final class ScrollChestModifier extends LootModifier {

    public static final ResourceLocation ID = EssentialCraft5.id("ancient_scroll_chests");

    /**
     * 校验要做在 MapCodec 上再 {@code .codec()}：Forge 按 type 分发时只把 MapCodec 摊平在同一层，
     * 直接对 Codec 做 flatXmap 会变成去读 {@code value} 字段（加载时报「Not a JSON object: null」，修改器整个不生效）。
     */
    public static final MapCodec<ScrollChestModifier> CODEC = RecordCodecBuilder.<ScrollChestModifier>mapCodec(inst -> inst.group(
                    LOOT_CONDITIONS_CODEC.fieldOf("conditions").forGetter(m -> m.conditions),
                    Codec.floatRange(0F, 1F).fieldOf("chance").forGetter(m -> m.chance),
                    Codec.intRange(0, ScrollVolumes.COUNT - 1).fieldOf("min").forGetter(m -> m.min),
                    Codec.intRange(0, ScrollVolumes.COUNT - 1).fieldOf("max").forGetter(m -> m.max),
                    Level.RESOURCE_KEY_CODEC.listOf().fieldOf("dimensions").forGetter(m -> m.dimensions))
            .apply(inst, ScrollChestModifier::new))
            .flatXmap(ScrollChestModifier::checked, ScrollChestModifier::checked);

    private final float chance;
    private final int min;
    private final int max;
    private final List<ResourceKey<Level>> dimensions;

    public ScrollChestModifier(LootItemCondition[] conditions, float chance, int min, int max, List<ResourceKey<Level>> dimensions) {
        super(conditions);
        this.chance = chance;
        this.min = min;
        this.max = max;
        this.dimensions = List.copyOf(dimensions);
    }

    private static DataResult<ScrollChestModifier> checked(ScrollChestModifier modifier) {
        return modifier.min <= modifier.max ? DataResult.success(modifier)
                : DataResult.error(() -> "ancient_scroll_chests 的 min 不能大于 max：" + modifier.min + " / " + modifier.max);
    }

    // 本模组自己的表里另有残卷池，不在这里加；出生奖励箱也不管
    public static boolean isChestTable(@Nullable ResourceLocation table) {
        return table != null && table.getPath().startsWith("chests/")
                && !table.getNamespace().equals(EssentialCraft5.MODID)
                && !table.equals(BuiltInLootTables.SPAWN_BONUS_CHEST.location());
    }

    @Override
    protected @NotNull ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        if (!isChestTable(context.getQueriedLootTableId()) || !dimensions.contains(context.getLevel().dimension())
                || !ECScrolls.Config.values().enabled()) {
            return generatedLoot;
        }
        Entity opener = context.getParamOrNull(LootContextParams.THIS_ENTITY);
        if (!(opener instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return generatedLoot;
        }
        List<Integer> missing = new ArrayList<>();
        for (int v = min; v <= max; v++) {
            if (!ScrollVolumes.has(player, v)) {
                missing.add(v);
            }
        }
        if (missing.isEmpty() || context.getRandom().nextFloat() >= chance) {
            return generatedLoot;
        }
        int volume = missing.get(context.getRandom().nextInt(missing.size()));
        generatedLoot.add(AncientScrollItem.of(volume, 1));
        ScrollVolumes.markGiven(player, volume);
        return generatedLoot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }

    // 类名、方法名带模块前缀：同包的事件处理器不能撞名
    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class ScrollChestRegistration {

        private ScrollChestRegistration() {
        }

        @SubscribeEvent
        public static void registerScrollChestModifier(RegisterEvent event) {
            event.register(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, helper -> helper.register(ID, CODEC));
        }
    }
}
