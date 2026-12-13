package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.network.ECNetwork;
import com.flameforge.essentialcraft5.network.S2CVerdictJudgmentPacket;
import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.EmberForgeBlock;
import com.flameforge.essentialcraft5.blockentity.EmberForgeBlockEntity;
import com.flameforge.essentialcraft5.client.model.ForgedSwordModelBuilder;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.EmberInlayItem;
import com.flameforge.essentialcraft5.item.ForgedElementalSwordItem;
import com.flameforge.essentialcraft5.item.MatrixTraits;
import com.flameforge.essentialcraft5.item.VerdictBladeItem;
import com.flameforge.essentialcraft5.structure.StructurePattern;
import com.flameforge.essentialcraft5.structure.StructurePatterns;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

// 新旧注册名：emberForge → ember_forge；elementalSword → forged_elemental_sword，原名转换后和元素工具剑 elemental_sword 重名，改名。
// 原作锻炉 registerBlockSimple(…, 1, 1, 0)：先抗爆后硬度，换算成抗爆 1.0；不透光度 0，天空光穿过。
// 玩家视角、规则和与原作的不同见 EmberForgeBlockEntity、ForgedElementalSwordItem 的类注释。
// 裁决之刃是单层手持模型，元素和余烬只写在提示框里，不走 forged_sword 的分层模型。
public final class ECEmberForge {

    // 登记处写的是同一个字面量：手册离线检查按字面量找登记
    public static final ResourceLocation STRUCTURE_ID = EssentialCraft5.id("ember_forge");

    public static final DeferredBlock<EmberForgeBlock> EMBER_FORGE = ECBlocks.register("ember_forge",
            () -> new EmberForgeBlock(ECBlocks.machine(MapColor.STONE, 1F, ECBlocks.legacyResistance(1F, 1F, true)).noOcclusion()),
            BlockSpec.of((provider, block) -> provider.simpleBlockWithItem(block,
                    provider.models().cubeTop(provider.name(block), provider.tex("block/fortifiedstone"), provider.tex("block/ember_anvil_top")))));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EmberForgeBlockEntity>> EMBER_FORGE_BE =
            ECBlockEntities.type("ember_forge", EmberForgeBlockEntity::new, EMBER_FORGE);

    // 模型 lambda 只在 datagen 时执行，ForgedSwordModelBuilder 在 client 包，专用服不会加载
    public static final DeferredItem<ForgedElementalSwordItem> FORGED_ELEMENTAL_SWORD = ECItems.register("forged_elemental_sword",
            () -> new ForgedElementalSwordItem(new Item.Properties()),
            ItemSpec.of((provider, item) -> ForgedSwordModelBuilder.swordItem(provider, item)));

    public static final DeferredItem<VerdictBladeItem> VERDICT_BLADE = ECItems.register("verdict_blade",
            () -> new VerdictBladeItem(new Item.Properties()),
            ItemSpec.handheld("item/tools/verdict_blade").tags(ItemTags.SWORDS));

    public static final DeferredItem<EmberInlayItem> EMBER_INLAY = ECItems.register("ember_inlay",
            () -> new EmberInlayItem(new Item.Properties()),
            ItemSpec.of((provider, item) -> provider.generated(item, "item/misc/ember_inlay_base")
                    .texture("layer1", provider.tex("item/misc/ember_inlay_a"))
                    .texture("layer2", provider.tex("item/misc/ember_inlay_b"))));

    // 由代码发：第一次从铁砧取走嵌好的武器时
    public static final ResourceLocation ADVANCEMENT_EMBER_INLAY = EssentialCraft5.id("guide/void_machines/ember_inlay");

    // 结构字段写在它引用的 RegistryObject 之后，别的模块的方块用 lambda 取

    public static final StructurePattern.Rule VOID_STONE = StructurePattern.Rule.block(() -> ECVoid.VOID_STONE.get(),
            "structure.essentialcraft5.ember_forge.void_stone");
    // 任意颜色；魔力、米斯莱护板不算，同原作
    public static final StructurePattern.Rule PALE_PLATING = StructurePattern.Rule.block(() -> ECAlloys.PALE_PLATING.get(),
            "structure.essentialcraft5.ember_forge.pale_plating");
    // 任意颜色；淡青、米斯莱护板不算，同原作
    public static final StructurePattern.Rule MAGIC_PLATING = StructurePattern.Rule.block(() -> ECAlloys.MAGIC_PLATING.get(),
            "structure.essentialcraft5.ember_forge.magic_plating");

    // 放东西的 8 格（淡青护板、魔力护板正上方）不在结构里：原作不查，东西本来就占着那一格
    public static final StructurePattern STRUCTURE = StructurePatterns.register(EssentialCraft5.id("ember_forge"),
            StructurePattern.builder()
                    .where('V', VOID_STONE)
                    .where('P', PALE_PLATING)
                    .where('M', MAGIC_PLATING)
                    .where('F', StructurePattern.Rule.block(EMBER_FORGE))
                    .anchor('F')
                    .layer("VVVVV", "VVVVV", "VVVVV", "VVVVV", "VVVVV")   // y = −1
                    .layer("V P V", "     ", "P F P", "     ", "V P V")   // y = 0：锻炉层
                    .layer("M   M", "     ", "     ", "     ", "M   M")   // y = +1：四角魔力护板
                    .build());

    private ECEmberForge() {
    }

    public static void init() {
        ECConfig.machine(EmberForgeBlockEntity.Config::define);
        ECConfig.general(ForgedElementalSwordItem.Config::define);
        ECConfig.general(EmberInlayItem.Config::define);
        ECConfig.general(VerdictBladeItem.Config::define);
        MatrixTraits.registerWeaponMultiplier(VERDICT_BLADE, VerdictBladeItem.Config::traitMultiplier);
        // 断罪松手时的画面；处理器只在客户端调，VerdictClient 到执行时才加载
        ECNetwork.registerS2C(S2CVerdictJudgmentPacket.class, S2CVerdictJudgmentPacket::encode, S2CVerdictJudgmentPacket::decode,
                S2CVerdictJudgmentPacket::handleClient);
    }
}
