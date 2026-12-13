package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.api.MRUResistance;
import com.flameforge.essentialcraft5.api.MRUVision;
import com.flameforge.essentialcraft5.entity.MRUPresenceEntity;
import com.flameforge.essentialcraft5.item.ElementalTier;
import com.flameforge.essentialcraft5.item.MRUMoverItem;
import com.flameforge.essentialcraft5.item.MRUPresenceSpawnEggItem;
import com.flameforge.essentialcraft5.item.MatrixProjectionItem;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECGear;
import com.flameforge.essentialcraft5.registry.ECMRUCU;
import com.flameforge.essentialcraft5.registry.ECMaterials;
import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(EssentialCraft5.MODID)
@PrefixGameTestTemplate(false)
public final class GearTests {

    private static final String EMPTY = "empty";
    private static final float EPSILON = 1.0E-5F;

    private GearTests() {
    }

    private static boolean near(double actual, double expected) {
        return Math.abs(actual - expected) < EPSILON;
    }

    private static void wearFullMHS(Player player) {
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ECGear.MHS_HELMET.get()));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ECGear.MHS_CHESTPLATE.get()));
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ECGear.MHS_LEGGINGS.get()));
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(ECGear.MHS_BOOTS.get()));
    }

    @GameTest(template = EMPTY)
    public static void mhsFullSetVulnerability(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.CREATIVE);
        wearFullMHS(player);
        float corruption = MRUResistance.vulnerability(player, MRUResistance.Type.MRU_CORRUPTION);
        float radiation = MRUResistance.vulnerability(player, MRUResistance.Type.CORRUPTION_RADIATION);
        float hoanna = MRUResistance.vulnerability(player, MRUResistance.Type.HOANNA_RADIATION);
        helper.assertTrue(near(corruption, 0.75F), "全套 MRU 腐化易伤应为 0.75，实际 " + corruption);
        helper.assertTrue(near(radiation, 0.875F), "全套腐化辐射易伤应为 0.875，实际 " + radiation);
        helper.assertTrue(near(hoanna, 0.9F), "全套海纳尔辐射易伤应为 0.9，实际 " + hoanna);
        helper.assertTrue(MRUPresenceEntity.matrixDamage(1, corruption) == 1 && MRUPresenceEntity.matrixDamage(2, corruption) == 3,
                "全套时聚集体矩阵损伤应为 1 级 1 点、2 级 3 点（手册写的数）");

        // 手册里「穿 1 / 2 / 3 件」那几行
        int[][] expected = {{6, 12}, {3, 6}, {2, 4}};
        EquipmentSlot[] order = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST};
        for (int removed = 0; removed < 3; removed++) {
            player.setItemSlot(order[removed], ItemStack.EMPTY);
            int pieces = 3 - removed;
            float vulnerability = MRUResistance.vulnerability(player, MRUResistance.Type.MRU_CORRUPTION);
            helper.assertTrue(near(vulnerability, 1F - 0.25F * pieces / 4F), pieces + " 件时易伤应为 " + (1F - 0.25F * pieces / 4F) + "，实际 " + vulnerability);
            int[] row = expected[pieces - 1];
            helper.assertTrue(MRUPresenceEntity.matrixDamage(1, vulnerability) == row[0] && MRUPresenceEntity.matrixDamage(2, vulnerability) == row[1],
                    pieces + " 件时矩阵损伤应为 " + row[0] + " / " + row[1]);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void mhsArmorValues(GameTestHelper helper) {
        ArmorItem[] pieces = {ECGear.MHS_HELMET.get(), ECGear.MHS_CHESTPLATE.get(), ECGear.MHS_LEGGINGS.get(), ECGear.MHS_BOOTS.get()};
        int[] defense = {3, 8, 6, 3};
        int[] durability = {512, 1536, 1024, 512};
        for (int i = 0; i < 4; i++) {
            helper.assertTrue(pieces[i].getDefense() == defense[i], pieces[i] + " 护甲值应为 " + defense[i] + "，实际 " + pieces[i].getDefense());
            helper.assertTrue(new ItemStack(pieces[i]).getMaxDamage() == durability[i],
                    pieces[i] + " 耐久应为 " + durability[i]);
            double toughness = mods(new ItemStack(pieces[i]), pieces[i].getEquipmentSlot()).get(Attributes.ARMOR_TOUGHNESS).stream()
                    .mapToDouble(AttributeModifier::amount).sum();
            helper.assertTrue(toughness == 2D, "魔力防护每件韧性 2，实际 " + toughness);
        }
        helper.assertTrue(pieces[0].getEnchantmentValue() == 25, "附魔能力应为 25");
        String legs = String.valueOf(pieces[2].getArmorTexture(new ItemStack(pieces[2]), null, EquipmentSlot.LEGS, null, false));
        String chest = String.valueOf(pieces[1].getArmorTexture(new ItemStack(pieces[1]), null, EquipmentSlot.CHEST, null, false));
        helper.assertTrue(legs != null && legs.endsWith("armorec3magic_1.png"), "护腿应用 _1 贴图，实际 " + legs);
        helper.assertTrue(chest != null && chest.endsWith("armorec3magic_0.png"), "胸甲应用 _0 贴图，实际 " + chest);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void mruVisionItems(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.CREATIVE);
        helper.assertFalse(MRUVision.canSee(player), "空手不应看见 MRU");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ECGear.MAGIC_MONOCLE.get()));
        helper.assertTrue(MRUVision.canSee(player), "主手拿单片镜应能看见 MRU（mru_vision 标签，需先跑 runData）");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ECGear.MRU_MOVER_T2.get()));
        helper.assertTrue(MRUVision.canSee(player), "副手拿二阶魔杖应能看见 MRU");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);

        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ECGear.MHS_HELMET.get()));
        helper.assertTrue(MRUVision.canSee(player), "戴魔力防护头盔应能看见 MRU");

        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ECGear.MAGIC_MONOCLE.get()));
        helper.assertTrue(MRUVision.canSee(player), "单片镜戴在头盔槽应能看见 MRU（D12）");
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ECGear.MHS_CHESTPLATE.get()));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ECGear.MHS_CHESTPLATE.get()));
        helper.assertFalse(MRUVision.canSee(player), "防护胸甲不应让人看见 MRU");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ECMRUCU.MRU_MOVER.get()));
        helper.assertFalse(MRUVision.canSee(player), "一阶魔杖原作不在可见列表里");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void monocleEquipsToHead(GameTestHelper helper) {
        ItemStack monocle = new ItemStack(ECGear.MAGIC_MONOCLE.get());
        helper.assertFalse(monocle.isDamageableItem(), "单片镜不应有耐久（D12）");

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.assertTrue(player.getEquipmentSlotForItem(monocle) == EquipmentSlot.HEAD, "单片镜应归头盔槽");
        player.setItemInHand(InteractionHand.MAIN_HAND, monocle);
        InteractionResultHolder<ItemStack> result = monocle.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        player.setItemInHand(InteractionHand.MAIN_HAND, result.getObject());
        helper.assertTrue(result.getResult().consumesAction(), "右键应戴上单片镜，实际 " + result.getResult());
        helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).is(ECGear.MAGIC_MONOCLE.get()), "单片镜应到了头盔槽");
        helper.assertTrue(player.getMainHandItem().isEmpty(), "手里应空了");
        helper.succeed();
    }

    private static void useFully(ServerLevel level, Player player, ItemStack stack) {
        for (int remaining = MatrixProjectionItem.USE_DURATION; remaining > 0; remaining--) {
            stack.getItem().onUseTick(level, player, stack, remaining);
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, stack.getItem().finishUsingItem(stack, level, player));
    }

    @GameTest(template = EMPTY)
    public static void projectionChangesMatrixType(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        IPlayerData data = PlayerDataEvents.get(player);
        helper.assertTrue(data != null, "模拟玩家应挂着玩家数据");
        data.setMatrixType(0);

        ItemStack chaos = new ItemStack(ECMaterials.CHAOS_MATRIX_PROJECTION.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, chaos);
        chaos.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(MatrixProjectionItem.isOwner(chaos, player), "第一次右键应记下主人");
        helper.assertFalse(player.isUsingItem(), "记主人那一下不应开始使用");

        InteractionResultHolder<ItemStack> start = chaos.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(start.getResult() == InteractionResult.CONSUME && player.isUsingItem(), "主人右键应开始使用");
        helper.assertTrue(chaos.getUseDuration(player) == 200, "应举 200 刻");
        player.stopUsingItem();

        useFully(level, player, chaos);
        helper.assertTrue(data.getMatrixType() == 1, "用完混沌投影矩阵类型应为 1（混沌），实际 " + data.getMatrixType());
        helper.assertTrue(player.getMainHandItem().isEmpty(), "投影应被用掉");
        helper.assertTrue(player.hasEffect(MobEffects.WITHER) && player.hasEffect(MobEffects.WEAKNESS)
                && player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && player.hasEffect(MobEffects.DIG_SLOWDOWN)
                && player.hasEffect(MobEffects.HUNGER), "用完应挂上凋零、虚弱、缓慢、挖掘疲劳、饥饿");
        helper.assertTrue(player.getEffect(MobEffects.WEAKNESS).getAmplifier() == 4
                        && player.getEffect(MobEffects.WITHER).getDuration() == MatrixProjectionItem.AFTERMATH_TICKS,
                "虚弱应为 V 级、凋零 760 刻");
        helper.assertTrue(player.hasEffect(MobEffects.CONFUSION) && player.hasEffect(MobEffects.BLINDNESS), "使用过程中应给反胃和失明");
        helper.assertTrue(player.getEffect(MobEffects.BLINDNESS).getDuration() > 1900, "失明应持续到用完后约 100 秒");

        ItemStack empty = new ItemStack(ECMaterials.EMPTY_MATRIX_PROJECTION.get());
        MatrixProjectionItem.setOwner(empty, player);
        player.setItemInHand(InteractionHand.MAIN_HAND, empty);
        useFully(level, player, empty);
        helper.assertTrue(data.getMatrixType() == 0, "空白投影应把矩阵类型改回 0（中性），实际 " + data.getMatrixType());
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void projectionRejectsOthers(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        Player other = helper.makeMockPlayer(GameType.SURVIVAL);
        IPlayerData data = PlayerDataEvents.get(other);
        helper.assertTrue(data != null, "模拟玩家应挂着玩家数据");
        data.setMatrixType(0);

        ItemStack frozen = new ItemStack(ECMaterials.FROZEN_MATRIX_PROJECTION.get());
        MatrixProjectionItem.setOwner(frozen, owner);
        other.setItemInHand(InteractionHand.MAIN_HAND, frozen);
        InteractionResultHolder<ItemStack> result = frozen.use(level, other, InteractionHand.MAIN_HAND);
        helper.assertFalse(result.getResult().consumesAction(), "别人的投影右键不应成功");
        helper.assertFalse(other.isUsingItem(), "别人的投影不应开始使用");

        ItemStack after = frozen.getItem().finishUsingItem(frozen, level, other);
        helper.assertTrue(after.getCount() == 1 && data.getMatrixType() == 0, "非主人不应改矩阵类型、不应消耗投影");
        helper.assertTrue(MatrixProjectionItem.isOwner(frozen, owner), "主人不应被改掉");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void spawnEggReleases500(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos floor = new BlockPos(2, 1, 2);
        helper.setBlock(floor, Blocks.STONE);
        BlockPos absFloor = helper.absolutePos(floor);

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack eggs = new ItemStack(ECGear.MRU_PRESENCE_SPAWN_EGG.get(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, eggs);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absFloor).add(0D, 0.5D, 0D), Direction.UP, absFloor, false);
        InteractionResult result = eggs.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        helper.assertTrue(result.consumesAction(), "对方块使用刷怪蛋应成功，实际 " + result);

        Vec3 expected = Vec3.atCenterOf(absFloor.above());
        List<MRUPresenceEntity> found = level.getEntitiesOfClass(MRUPresenceEntity.class, new AABB(absFloor.above()).inflate(1D), Entity::isAlive);
        try {
            helper.assertTrue(found.size() == 1, "应放出 1 个聚集体，实际 " + found.size());
            MRUPresenceEntity presence = found.get(0);
            helper.assertTrue(presence.getMRU() == MRUPresenceSpawnEggItem.MRU, "聚集体应有 500 MRU（原作是 0），实际 " + presence.getMRU());
            helper.assertTrue(near(presence.getBalance(), 1F), "平衡值应为 1，实际 " + presence.getBalance());
            helper.assertTrue(presence.isAlwaysStay() && !presence.getFlag(), "应 alwaysStay=true、flag=false");
            helper.assertTrue(presence.position().distanceTo(expected) < 0.01D, "应放在方块上面那格的正中，实际 " + presence.position());
            helper.assertTrue(eggs.getCount() == 1, "生存模式应消耗一个");

            player.getAbilities().instabuild = true;
            eggs.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
            helper.assertTrue(eggs.getCount() == 1, "创造模式不应消耗");
        } finally {
            level.getEntitiesOfClass(MRUPresenceEntity.class, new AABB(absFloor.above()).inflate(1D), Entity::isAlive).forEach(Entity::discard);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void elementalPickaxeMinesObsidian(GameTestHelper helper) {
        BlockState obsidian = Blocks.OBSIDIAN.defaultBlockState();
        ItemStack elemental = new ItemStack(ECGear.ELEMENTAL_PICKAXE.get());
        ItemStack weak = new ItemStack(ECGear.WEAK_ELEMENTAL_PICKAXE.get());
        helper.assertTrue(elemental.isCorrectToolForDrops(obsidian), "元素镐应能挖黑曜石");
        helper.assertTrue(near(elemental.getDestroySpeed(obsidian), 15F), "元素镐挖掘速度应为 15，实际 " + elemental.getDestroySpeed(obsidian));
        helper.assertTrue(weak.isCorrectToolForDrops(obsidian), "弱化元素镐（钻石级）应能挖黑曜石");
        helper.assertTrue(near(weak.getDestroySpeed(obsidian), 7F), "弱化元素镐挖掘速度应为 7");
        helper.assertFalse(new ItemStack(Items.IRON_PICKAXE).isCorrectToolForDrops(obsidian), "铁镐不应能挖黑曜石（对照）");
        helper.assertTrue(elemental.getMaxDamage() == 3568 && weak.getMaxDamage() == 754, "耐久应为 3568 / 754");

        helper.assertTrue(ElementalTier.ELEMENTAL.getIncorrectBlocksForDrops().equals(Tiers.NETHERITE.getIncorrectBlocksForDrops()),
                "元素材料挖不了的方块应和下界合金一样，实际 " + ElementalTier.ELEMENTAL.getIncorrectBlocksForDrops());
        helper.assertTrue(ElementalTier.WEAKENED.getIncorrectBlocksForDrops().equals(Tiers.DIAMOND.getIncorrectBlocksForDrops()),
                "弱化元素材料挖不了的方块应和钻石一样，实际 " + ElementalTier.WEAKENED.getIncorrectBlocksForDrops());
        helper.assertTrue(ECGear.NEEDS_ELEMENTAL_TOOL != null && ElementalTier.WEAKENED.getTag() == null,
                "元素材料带 needs_elemental_tool 标签，弱化元素不带");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void elementalAxeAttackFixed(GameTestHelper helper) {
        checkAxe(helper, ECGear.ELEMENTAL_AXE.get(), 10D);
        checkAxe(helper, ECGear.WEAK_ELEMENTAL_AXE.get(), 8D);
        helper.succeed();
    }

    private static Multimap<Holder<Attribute>, AttributeModifier> mods(ItemStack stack, EquipmentSlot slot) {
        Multimap<Holder<Attribute>, AttributeModifier> map = ArrayListMultimap.create();
        stack.forEachModifier(slot, map::put);
        return map;
    }

    private static void checkAxe(GameTestHelper helper, Item axe, double damage) {
        ItemStack stack = new ItemStack(axe);
        double speed = mods(stack, EquipmentSlot.MAINHAND).get(Attributes.ATTACK_SPEED).stream()
                .mapToDouble(AttributeModifier::amount).sum();
        double attack = mods(stack, EquipmentSlot.MAINHAND).get(Attributes.ATTACK_DAMAGE).stream()
                .mapToDouble(AttributeModifier::amount).sum();
        helper.assertTrue(near(speed, -3D), axe + " 攻速修正应为 -3，实际 " + speed);
        helper.assertTrue(near(attack, damage), axe + " 攻击修正应为 " + damage + "，实际 " + attack);
    }

    @GameTest(template = EMPTY)
    public static void moverT2PullsAndWears(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 target = helper.absoluteVec(new Vec3(2.5D, 1.5D, 4.5D));
        MRUPresenceEntity presence = MRUPresenceEntity.create(level, target.x, target.y, target.z, 500, 1F, false, true);
        level.addFreshEntity(presence);
        try {
            // MRUMoverItem.mayMove 只认真玩家，假玩家、模拟玩家都挪不动，这里用生存模式的真玩家
            Player player = ProtectionFrameworkTests.realPlayer(helper);
            Vec3 feet = helper.absoluteVec(new Vec3(2.5D, 1.5D, 0.5D));
            player.moveTo(feet.x, feet.y, feet.z, 0F, 0F);

            ItemStack wand = new ItemStack(ECGear.MRU_MOVER_T2.get());
            helper.assertTrue(wand.getMaxDamage() == 1536, "二阶魔杖耐久应为 1536");
            helper.assertTrue(wand.getItem() instanceof MRUMoverItem, "二阶魔杖应复用一阶的类");
            double before = presence.getZ();
            wand.getItem().onUseTick(level, player, wand, 72000);
            helper.assertTrue(near(presence.getZ() - before, -0.1D), "不潜行时应往玩家这边拉 0.1 格，实际 " + (presence.getZ() - before));
            helper.assertTrue(wand.getDamageValue() == 1, "拉动时第 72000 刻（20 的倍数）应掉 1 点耐久，实际 " + wand.getDamageValue());
            wand.getItem().onUseTick(level, player, wand, 71999);
            helper.assertTrue(wand.getDamageValue() == 1, "不是 20 的倍数的刻不掉耐久");
        } finally {
            presence.discard();
        }
        helper.succeed();
    }
}
