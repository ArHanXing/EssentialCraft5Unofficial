package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

// 模块只在自己的注册类里写静态字段，属性、刷怪位置、刷怪蛋也在这里登记，不用自己监听那两个事件。
// attributes / spawnPlacement 必须在模组构造阶段调（静态字段或 init() 里），两个事件在注册表事件之后才发；活体实体必须登记属性，否则一生成就崩。
// 自然生成的群系、权重、数量是 forge:add_spawns 数据；spawnPlacement 只管这一格能不能刷，刷怪蛋、/summon 不查它，刷怪笼照原版也要过它。
// mru_presence 仍在 ECMRUCU 里用 RegisterEvent 注册，注册名不变；聚集体不是 Mob，也不用这里的刷怪蛋。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ECEntities {

    private static final List<Consumer<EntityAttributeCreationEvent>> ATTRIBUTES = new ArrayList<>();
    private static final List<Consumer<SpawnPlacementRegisterEvent>> PLACEMENTS = new ArrayList<>();
    private static final List<RegistryObject<SpawnEgg>> SPAWN_EGGS = new ArrayList<>();

    private ECEntities() {
    }

    /** 由 ECRegistries.register() 调，只为触发类加载 */
    static void init() {
    }

    // builder 在注册表事件里才 build。
    // 原作 registerEntity 的 trackingRange 按格换成区块：clientTrackingRange(trackingRange / 16)；tickDelay 照搬给 updateInterval
    public static <T extends Entity> RegistryObject<EntityType<T>> register(String name, EntityType.Builder<T> builder) {
        Objects.requireNonNull(builder, "builder");
        String id = EssentialCraft5.id(name).toString();
        return ECRegistries.ENTITY_TYPES.register(name, () -> builder.build(id));
    }

    public static void attributes(Supplier<? extends EntityType<? extends LivingEntity>> type,
                                  Supplier<AttributeSupplier.Builder> attributes) {
        ATTRIBUTES.add(event -> event.put(type.get(), attributes.get().build()));
    }

    // 本模组自己的实体用 REPLACE；刷怪表本身在 forge:add_spawns 数据里
    public static <T extends Mob> void spawnPlacement(Supplier<EntityType<T>> type, SpawnPlacements.Type placement,
                                                      Heightmap.Types heightmap, SpawnPlacements.SpawnPredicate<T> predicate) {
        PLACEMENTS.add(event -> event.register(type.get(), placement, heightmap, predicate,
                SpawnPlacementRegisterEvent.Operation.REPLACE));
    }

    // forge:add_spawns 写 #minecraft:is_overworld 会把蘑菇岛和深暗之域也算进去；
    // 原作只挑有怪物刷怪表的群系，这两个原版都不刷怪物，照原作的意思保持不刷
    @SafeVarargs
    public static <T extends Mob> SpawnPlacements.SpawnPredicate<T> notInBiomes(SpawnPlacements.SpawnPredicate<T> base,
                                                                              ResourceKey<Biome>... excluded) {
        List<ResourceKey<Biome>> keys = List.of(excluded);
        return (type, level, spawnType, pos, random) -> {
            Holder<Biome> biome = level.getBiome(pos);
            for (ResourceKey<Biome> key : keys) {
                if (biome.is(key)) {
                    return false;
                }
            }
            return base.test(type, level, spawnType, pos, random);
        };
    }

    // background 是蛋壳底色，highlight 是斑点色；注册名要和命名表 tools/id_map_items.json 对得上
    public static RegistryObject<SpawnEgg> spawnEgg(String name, Supplier<? extends EntityType<? extends Mob>> type,
                                                    int background, int highlight) {
        return spawnEgg(name, type, background, highlight, false);
    }

    public static RegistryObject<SpawnEgg> spawnEgg(String name, Supplier<? extends EntityType<? extends Mob>> type,
                                                    int background, int highlight, boolean changesSpawner) {
        RegistryObject<SpawnEgg> egg = ECItems.register(name,
                () -> new SpawnEgg(type, background, highlight, new Item.Properties(), changesSpawner),
                ItemSpec.of((provider, item) -> provider.withExistingParent(provider.name(item), provider.mcLoc("item/template_spawn_egg"))));
        SPAWN_EGGS.add(egg);
        return egg;
    }

    @SubscribeEvent
    public static void createAttributes(EntityAttributeCreationEvent event) {
        ATTRIBUTES.forEach(action -> action.accept(event));
    }

    @SubscribeEvent
    public static void registerSpawnPlacements(SpawnPlacementRegisterEvent event) {
        PLACEMENTS.forEach(action -> action.accept(event));
    }

    @SubscribeEvent
    public static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            SPAWN_EGGS.forEach(egg -> event.accept(egg.get()));
        }
    }

    // 默认右键刷怪笼不改类型，像点普通方块一样在旁边放出一只：本模组的蛋只有创造模式拿得到，但为防刷怪塔默认不开这个口子。
    // 别的行为全部照原版 ForgeSpawnEggItem
    public static class SpawnEgg extends ForgeSpawnEggItem {

        private final boolean changesSpawner;

        public SpawnEgg(Supplier<? extends EntityType<? extends Mob>> type, int backgroundColor, int highlightColor,
                        Item.Properties properties, boolean changesSpawner) {
            super(type, backgroundColor, highlightColor, properties);
            this.changesSpawner = changesSpawner;
        }

        public boolean changesSpawner() {
            return changesSpawner;
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            if (changesSpawner || !(context.getLevel() instanceof ServerLevel level)
                    || !(level.getBlockEntity(context.getClickedPos()) instanceof SpawnerBlockEntity)) {
                return super.useOn(context);
            }
            // 同原版 SpawnEggItem.useOn 的非刷怪笼分支：刷怪笼有碰撞箱，放在点到的那一面外侧
            ItemStack stack = context.getItemInHand();
            BlockPos clicked = context.getClickedPos();
            BlockState state = level.getBlockState(clicked);
            BlockPos pos = state.getCollisionShape(level, clicked).isEmpty() ? clicked : clicked.relative(context.getClickedFace());
            EntityType<?> type = getType(stack.getTag());
            if (type.spawn(level, stack, context.getPlayer(), pos, MobSpawnType.SPAWN_EGG, true,
                    !Objects.equals(clicked, pos) && context.getClickedFace() == Direction.UP) != null) {
                stack.shrink(1);
                level.gameEvent(context.getPlayer(), GameEvent.ENTITY_PLACE, clicked);
            }
            return InteractionResult.CONSUME;
        }
    }
}
