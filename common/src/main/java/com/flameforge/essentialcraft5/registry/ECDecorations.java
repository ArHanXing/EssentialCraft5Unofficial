package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.FancyBlock;
import com.flameforge.essentialcraft5.block.FancyMaterial;
import com.flameforge.essentialcraft5.block.FancyMimicBlock;
import com.flameforge.essentialcraft5.block.FancyPattern;
import com.flameforge.essentialcraft5.block.camo.Camo;
import com.flameforge.essentialcraft5.blockentity.FancyMimicBlockEntity;
import com.flameforge.essentialcraft5.item.MagicalChiselItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

// magicalChisel → magical_chisel；fancyBlock.底材（meta 0~15）→ fancy_底材_花纹；fancyBlock.mimic → fancy_mimic_花纹。
// 字段名约定的例外：花纹方块、花纹拟态不各写一个字段，放在 FANCY、FANCY_MIMIC 两张表里；别的模块照约定按注册名从 BuiltInRegistries 取。
// 注册顺序就是创造栏顺序：底材为主、花纹按原作 meta 顺序，然后花纹拟态。
// 不进任何原料标签或结构标签，防刷（1 个底材换 4 个花纹），GameTest fancyNotUsableAsMaterial 断言；花纹拟态进 mimic_blacklist，不能被模仿。
public final class ECDecorations {

    public static final TagKey<Item> FANCY_BLOCKS = ECTags.modItem("fancy_blocks");
    public static final TagKey<Item> FANCY_MIMICS = ECTags.modItem("fancy_mimics");

    public static final DeferredItem<MagicalChiselItem> MAGICAL_CHISEL = ECItems.register("magical_chisel",
            () -> new MagicalChiselItem(new Item.Properties().durability(MagicalChiselItem.USES)),
            ItemSpec.handheld("item/tools/magicalchisel").decoration());

    public static final Map<FancyMaterial, Map<FancyPattern, DeferredBlock<FancyBlock>>> FANCY = registerFancyBlocks();

    public static final Map<FancyPattern, DeferredBlock<FancyMimicBlock>> FANCY_MIMIC = registerFancyMimics();

    // 必须写在 FANCY_MIMIC 之后：静态字段按顺序初始化
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FancyMimicBlockEntity>> FANCY_MIMIC_BE =
            ECBlockEntities.type("fancy_mimic", FancyMimicBlockEntity::new, fancyMimicSuppliers());

    private ECDecorations() {
    }

    public static DeferredBlock<FancyBlock> fancy(FancyMaterial material, FancyPattern pattern) {
        return FANCY.get(material).get(pattern);
    }

    public static DeferredBlock<FancyMimicBlock> fancyMimic(FancyPattern pattern) {
        return FANCY_MIMIC.get(pattern);
    }

    public static List<DeferredBlock<FancyBlock>> allFancy() {
        List<DeferredBlock<FancyBlock>> all = new ArrayList<>();
        for (Map<FancyPattern, DeferredBlock<FancyBlock>> row : FANCY.values()) {
            all.addAll(row.values());
        }
        return Collections.unmodifiableList(all);
    }

    public static ResourceLocation overlayModel(FancyPattern pattern) {
        return EssentialCraft5.id("block/fancy_overlay/" + pattern.id());
    }

    private static Map<FancyMaterial, Map<FancyPattern, DeferredBlock<FancyBlock>>> registerFancyBlocks() {
        Map<FancyMaterial, Map<FancyPattern, DeferredBlock<FancyBlock>>> table = new EnumMap<>(FancyMaterial.class);
        for (FancyMaterial material : FancyMaterial.values()) {
            Map<FancyPattern, DeferredBlock<FancyBlock>> row = new EnumMap<>(FancyPattern.class);
            for (FancyPattern pattern : FancyPattern.values()) {
                BlockSpec spec = BlockSpec.of(overlayedModel(material.texture(), pattern))
                        .itemTags(FANCY_BLOCKS)
                        .decoration();
                if (material.glassy()) {
                    spec.blockTags();   // 霜冻石（原作 Material.GLASS）空手可挖、镐不加速：不进 mineable
                }
                row.put(pattern, ECBlocks.register("fancy_" + material.id() + "_" + pattern.id(),
                        () -> new FancyBlock(material, pattern), spec));
            }
            table.put(material, Collections.unmodifiableMap(row));
        }
        return Collections.unmodifiableMap(table);
    }

    // 属性照拟态方块，原作硬度 3、抗爆 15，换算成抗爆 9；原作 BlockMimic 的 isFullCube 为假，液体、刷怪、闷人、视线、红石导体都照它。
    // 和拟态方块唯一的玩法区别是有碰撞箱
    private static Map<FancyPattern, DeferredBlock<FancyMimicBlock>> registerFancyMimics() {
        Map<FancyPattern, DeferredBlock<FancyMimicBlock>> table = new EnumMap<>(FancyPattern.class);
        for (FancyPattern pattern : FancyPattern.values()) {
            table.put(pattern, ECBlocks.register("fancy_mimic_" + pattern.id(),
                    () -> new FancyMimicBlock(ECBlocks.machine(MapColor.STONE, 3F, ECBlocks.legacyResistance(3F, 15F, true))
                            .noOcclusion()
                            .forceSolidOn()
                            .isValidSpawn((state, level, pos, type) -> false)
                            .isSuffocating((state, level, pos) -> false)
                            .isViewBlocking((state, level, pos) -> false)
                            .isRedstoneConductor((state, level, pos) -> false), pattern),
                    BlockSpec.of(fancyMimicModel(pattern))
                            .addBlockTags(Camo.MIMIC_BLACKLIST, BlockTags.PREVENT_MOB_SPAWNING_INSIDE)
                            .itemTags(FANCY_MIMICS)
                            .decoration()));
        }
        return Collections.unmodifiableMap(table);
    }

    @SuppressWarnings("unchecked")
    private static Supplier<? extends Block>[] fancyMimicSuppliers() {
        return FANCY_MIMIC.values().toArray(new Supplier[0]);
    }

    // 下面的模型方法只在 datagen 时执行

    // 不复用矿石的 ore_overlayed：它的里层 shade: false，底图会发亮
    private static BlockSpec.ModelGen overlayedModel(String baseTexture, FancyPattern pattern) {
        return (provider, block) -> provider.simpleBlockWithItem(block, provider.models()
                .withExistingParent(provider.name(block), provider.modLoc("block/fancy_overlayed"))
                .texture("base", provider.tex(baseTexture))
                .texture("overlay", provider.tex(pattern.overlayTexture()))
                .texture("particle", provider.tex(baseTexture))
                .renderType("cutout_mipped"));
    }

    private static BlockSpec.ModelGen fancyMimicModel(FancyPattern pattern) {
        BlockSpec.ModelGen own = overlayedModel("block/mimic", pattern);
        return (provider, block) -> {
            own.generate(provider, block);
            provider.models()
                    .withExistingParent(overlayModel(pattern).getPath(), provider.modLoc("block/fancy_overlay"))
                    .texture("out", provider.tex(pattern.overlayTexture()));
        };
    }

    public static void init() {
        for (Map.Entry<FancyPattern, DeferredBlock<FancyMimicBlock>> entry : FANCY_MIMIC.entrySet()) {
            Camo.registerCamoBlock(entry.getValue(), overlayModel(entry.getKey()));
        }
    }
}
