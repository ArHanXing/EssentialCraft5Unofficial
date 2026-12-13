package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.DyeableBlock;
import com.flameforge.essentialcraft5.block.LevitatorBlock;
import com.flameforge.essentialcraft5.block.SpreaderBlock;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.datagen.ECItemModelProvider;
import com.flameforge.essentialcraft5.item.bauble.MysticalAccessoryItem;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.model.generators.ItemModelBuilder;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * 「虚空材料与海纳尔遗物」：海纳尔遗迹（城镇废墟塔顶、古代墓穴出口房）箱子里的东西，
 * 以及城镇废墟用到的几种方块。原作里它们大多没有配方、只从遗迹里来（虚空石 / 玻璃 / 栅栏能合成，虚空板能在魔术师台上压；混凝土、悬浮器、散射器只能从城镇里挖）。
 * <p>
 * 新旧注册名（总表见 tools/id_map_*.json）：
 * <ul>
 *   <li>titanite / twinkling_titanite → titanite / twinkling_titanite；genItem:35 / 36 / 37 → void_plating / void_core / void_mru_reactor
 *       （魔术师台升级 ×6 / ×7.5 / ×10 早在 {@code api/MagicianTableUpgrades} 里按注册名登记好了，注册即生效；
 *       虚空板同时是枪身与 12 倍狙击镜材料，{@code gun/GunMaterials} 按「物品已注册」自动开放）。</li>
 *   <li>ember:0~7 → acidic / chaos / common / corrupted / crystal / divine / magical / flame_ember（原作一组 16 个，照搬；
 *       进物品标签 {@link #EMBERS}，余烬锻炉和 ε 腰带用）。原作 meta 8「unknown」是占位（不在创造栏、没有模型），不移植。</li>
 *   <li>bauble（ItemBaublesResistance）→ mystical_accessory（{@link MysticalAccessoryItem}：开箱时定属性，见该类）。</li>
 *   <li>voidStone / voidGlass（BlockDyeable）/ voidFence（BlockFenceEC）→ void_stone / void_glass / void_fence；concrete → concrete；
 *       levitator / spreader（BlockMRULevitator / BlockMRUSpreader）→ levitator / spreader。</li>
 *   <li>花纹方块 fancyBlock.concrete / fancyBlock.voidStone（meta 0~15）→ {@code fancy_concrete_<花纹>} / {@code fancy_void_stone_<花纹>}：
 *       底材表 {@code block/FancyMaterial} 加两行，由 ECDecorations 注册（配方 tools/gen/fancy_recipes.py）。</li>
 * </ul>
 * 其它文件：配方 data/essentialcraft5/recipes/void/（虚空石 / 玻璃 / 栅栏、魔术师台做虚空板；原作两条配方的矿辞 genTitanite 是笔误、原作做不出来，
 * 这里直接引用物品）；两张箱子表 loot_tables/chests/{town_tower,catacombs}.json（tools/gen/hoanna_loot.py 生成，id 在 {@code loot/HoannaLoot}）；
 * 战利品函数 {@code essentialcraft5:randomize_accessory}（{@code loot/RandomizeAccessoryFunction}）；地脉投影仪的海纳尔表（tools/gen/ley_projector_tables.py）；
 * 文字 tools/lang/keys/ecvoid.json；标签 tools/tags/ecvoid.json（虚空石进特斯拉线圈底座 {@code mru_coil_base}，虚空石 / 玻璃进富集仓外壳 {@code mrucuec_casing}）；
 * 进度 advancements/guide/hoanna/{relics,void_stone,void_plating}.json；客户端 {@code client/VoidClient}（神秘饰品模型属性、悬浮器 / 散射器粒子）；
 * MRU 抗性（虚空石 18、虚空玻璃 15）早在 {@code entity/MRUResistances} 的默认表里，注册即生效。
 * <p>
 * ε 腰带（{@link ECBaubles#DROPS_EMBERS}）的效果在 {@link VoidEmberEvents}。本模块没有配置、指令、网络包。
 */
public final class ECVoid {

    // 不进任何 c: 共享标签
    public static final TagKey<Item> EMBERS = ECTags.modItem("embers");

    public static final DeferredItem<Item> TITANITE = item("titanite", "item/misc/titanite");
    public static final DeferredItem<Item> TWINKLING_TITANITE = item("twinkling_titanite", "item/misc/twinkling_titanite");
    // 旧译「空白板」是误译
    public static final DeferredItem<Item> VOID_PLATING = item("void_plating", "item/misc/voidplating");
    // 旧译「无效的核心」是误译
    public static final DeferredItem<Item> VOID_CORE = item("void_core", "item/misc/voidcore");
    // 中文叫「MRU 反应核」，免得和反应堆方块同名
    public static final DeferredItem<Item> VOID_MRU_REACTOR = item("void_mru_reactor", "item/misc/voidmrureactor");

    public static final DeferredItem<Item> ACIDIC_EMBER = ember("acidic");
    public static final DeferredItem<Item> CHAOS_EMBER = ember("chaos");
    public static final DeferredItem<Item> COMMON_EMBER = ember("common");
    public static final DeferredItem<Item> CORRUPTED_EMBER = ember("corrupted");
    public static final DeferredItem<Item> CRYSTAL_EMBER = ember("crystal");
    public static final DeferredItem<Item> DIVINE_EMBER = ember("divine");
    public static final DeferredItem<Item> MAGICAL_EMBER = ember("magical");
    public static final DeferredItem<Item> FLAME_EMBER = ember("flame");

    /** 原作一组 16 个 */
    public static final int EMBER_STACK = 16;

    // 进三种 Curios 槽位标签，真正能戴进哪个槽由 NBT 里的形态决定
    public static final DeferredItem<MysticalAccessoryItem> MYSTICAL_ACCESSORY = ECItems.register("mystical_accessory",
            () -> new MysticalAccessoryItem(new Item.Properties().stacksTo(1)),
            ItemSpec.of(ECVoid::mysticalAccessoryModels).tags(ECTags.CURIOS_NECKLACE, ECTags.CURIOS_BELT, ECTags.CURIOS_RING));

    // 原作 setHardness(8).setResistance(150)，先硬度后抗爆，抗爆换算成 90
    // 只染纹路那层：原作整张乘色，底图平均亮度只有 24 / 255，16 色乘出来 L* 都在 10 以下、十几对分不清
    public static final DeferredBlock<DyeableBlock> VOID_STONE = ECBlocks.register("void_stone",
            () -> new DyeableBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(8F, ECBlocks.legacyResistance(8F, 150F, false))
                    .requiresCorrectToolForDrops(), false),
            BlockSpec.of(ECMaterials.veinedDyeableModel("block/voidstone", "block/voidstone_veins", false)));

    // 进 mineable/pickaxe 让镐加速，但不加 requiresCorrectToolForDrops：原作 Material.GLASS 空手也掉，硬度 8 拿什么挖都要约 12 秒
    // 走 translucent 层：贴图 alpha 在 196~255，照强化玻璃的 cutout 画会变成不透明的黑块；纹路各面外推 0.05 像素保证画在玻璃之后
    // 结构里不用它：半透明层大面积铺开要排序
    public static final DeferredBlock<DyeableBlock> VOID_GLASS = ECBlocks.register("void_glass",
            () -> new DyeableBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .instrument(NoteBlockInstrument.HAT)
                    .strength(8F, ECBlocks.legacyResistance(8F, 150F, false))
                    .sound(SoundType.GLASS)
                    .noOcclusion()
                    .isValidSpawn((state, level, pos, type) -> false)
                    .isRedstoneConductor((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false)
                    .isViewBlocking((state, level, pos) -> false), true),
            BlockSpec.of(ECMaterials.veinedDyeableModel("block/voidglass", "block/voidglass_veins", true)));

    public static final DeferredBlock<FenceBlock> VOID_FENCE = ECBlocks.register("void_fence",
            () -> new FenceBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(8F, ECBlocks.legacyResistance(8F, 150F, false))
                    .requiresCorrectToolForDrops()),
            BlockSpec.of((provider, block) -> {
                        ResourceLocation tex = provider.tex("block/voidstone");
                        provider.fenceBlock((FenceBlock) block, tex);
                        provider.itemModels().fenceInventory(provider.name(block), tex);
                    })
                    .addBlockTags(BlockTags.FENCES)
                    .itemTags(ItemTags.FENCES));

    // 原作不透光度 0 是顺手填的：光穿过实心方块、下面的洞穴漏天光，这里按普通不透光方块
    // 中文名保留「混凝土」：原版只有 <颜色>_concrete，没有裸 concrete，不冲突
    public static final DeferredBlock<Block> CONCRETE = ECBlocks.register("concrete",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(1F, ECBlocks.legacyResistance(1F, 1F, true))
                    .requiresCorrectToolForDrops()),
            BlockSpec.of(BlockSpec.cubeAll("block/firstworld/burnedconcrete")));

    // 原作 registerBlockSimple(…, 1, 100, 0)，先抗爆后硬度，换算成硬度 1、抗爆 60
    public static final DeferredBlock<LevitatorBlock> LEVITATOR = ECBlocks.register("levitator",
            () -> new LevitatorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(1F, ECBlocks.legacyResistance(1F, 100F, true))
                    .noOcclusion()
                    .requiresCorrectToolForDrops()),
            BlockSpec.of(BlockSpec.existing("levitator")));

    // 原作 registerBlockSimple(…, 1, 100, 0) + setLightLevel(1F)，换算成硬度 1、抗爆 60、亮度 15
    public static final DeferredBlock<SpreaderBlock> SPREADER = ECBlocks.register("spreader",
            () -> new SpreaderBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE)
                    .instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(1F, ECBlocks.legacyResistance(1F, 100F, true))
                    .lightLevel(state -> SpreaderBlock.LIGHT)
                    .noOcclusion()
                    .requiresCorrectToolForDrops()),
            BlockSpec.of(BlockSpec.existing("spreader")));

    private ECVoid() {
    }

    public static void init() {
    }

    public static List<DeferredItem<Item>> embers() {
        return List.of(ACIDIC_EMBER, CHAOS_EMBER, COMMON_EMBER, CORRUPTED_EMBER, CRYSTAL_EMBER, DIVINE_EMBER, MAGICAL_EMBER, FLAME_EMBER);
    }

    private static DeferredItem<Item> item(String name, String texture) {
        return ECItems.register(name, () -> new Item(new Item.Properties()), ItemSpec.generated(texture));
    }

    private static DeferredItem<Item> ember(String kind) {
        return ECItems.register(kind + "_ember", () -> new Item(new Item.Properties().stacksTo(EMBER_STACK)),
                ItemSpec.generated("item/misc/ember_" + kind).tags(EMBERS));
    }

    // override 取最后一个所有条件都 ≤ 属性值的那条，所以按阈值从小到大写
    // MODEL_PREDICATE = 形态 × 36 + 底 × 6 + 面，是整数，不夹到 0~1；没定形态的显示项链 0 / 0，同原作
    private static void mysticalAccessoryModels(ECItemModelProvider provider, Item item) {
        ItemModelBuilder main = layered(provider, provider.name(item), 0, 0, 0);
        for (int type = 0; type < MysticalAccessoryItem.TYPES; type++) {
            for (int bottom = 0; bottom < MysticalAccessoryItem.STYLES; bottom++) {
                for (int top = 0; top < MysticalAccessoryItem.STYLES; top++) {
                    String name = "item/mystical_accessory/" + MysticalAccessoryItem.KINDS[type] + "_" + bottom + "_" + top;
                    ItemModelBuilder variant = layered(provider, name, type, bottom, top);
                    main.override()
                            .predicate(MysticalAccessoryItem.MODEL_PREDICATE, MysticalAccessoryItem.modelIndex(type, bottom, top))
                            .model(variant)
                            .end();
                }
            }
        }
    }

    private static ItemModelBuilder layered(ECItemModelProvider provider, String name, int type, int bottom, int top) {
        String kind = MysticalAccessoryItem.KINDS[type];
        return provider.withExistingParent(name, provider.mcLoc("item/generated"))
                .texture("layer0", provider.tex("item/baubles/bauble_" + kind + "_" + bottom))
                .texture("layer1", provider.tex("item/baubles/bauble_" + kind + "_" + top + "_t"));
    }

    // 原作在死亡事件里直接生成掉落物，不管 doMobLoot、被救活或取消掉落也照掉；这里加进 LivingDropsEvent 的掉落列表
    // 饰品被 general.baubles.disabled 禁用时查不到（CuriosCompat 缓存）
    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class VoidEmberEvents {

        // 原作 rand.nextFloat() < 0.05F；配置没加载时用这个
        public static final float EMBER_CHANCE = 0.05F;
        static final int EMBER_CHANCE_PERCENT = 5;

        private VoidEmberEvents() {
        }

        @SubscribeEvent
        public static void onLivingDrops(LivingDropsEvent event) {
            LivingEntity victim = event.getEntity();
            if (victim.level().isClientSide) {
                return;
            }
            ItemStack ember = rollEmber(victim, event.getSource(), victim.getRandom());
            if (!ember.isEmpty()) {
                ItemEntity entity = new ItemEntity(victim.level(), victim.getX(), victim.getY(), victim.getZ(), ember);
                entity.setDefaultPickUpDelay();
                event.getDrops().add(entity);
            }
        }

        // 原作对所有生物和玩家都算，下蛋孵鸡、繁殖器、找朋友互杀都能刷余烬，余烬又是余烬锻炉的材料
        // 只认敌对生物以后，亲手打怪的正常玩法不受影响
        public static boolean isEmberVictim(LivingEntity victim) {
            return victim instanceof Enemy && !(victim instanceof Player);
        }

        public static ItemStack rollEmber(LivingEntity victim, @Nullable DamageSource source, RandomSource random) {
            if (source == null || !ECProtection.isRealPlayer(source.getEntity())) {
                return ItemStack.EMPTY;
            }
            Player killer = (Player) source.getEntity();
            Level level = victim.level();
            if (killer == victim || !isEmberVictim(victim) || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)
                    || !CuriosCompat.has(killer, ECBaubles.DROPS_EMBERS)) {
                return ItemStack.EMPTY;
            }
            if (random.nextFloat() >= ECBaubles.Limits.epsilonEmberChance()) {
                return ItemStack.EMPTY;
            }
            Optional<HolderSet.Named<Item>> tag = BuiltInRegistries.ITEM.getTag(EMBERS);
            if (tag.isEmpty() || tag.get().size() == 0) {
                return ItemStack.EMPTY;
            }
            Optional<Holder<Item>> picked = tag.get().getRandomElement(random);
            return picked.map(holder -> new ItemStack(holder.value())).orElse(ItemStack.EMPTY);
        }
    }
}
