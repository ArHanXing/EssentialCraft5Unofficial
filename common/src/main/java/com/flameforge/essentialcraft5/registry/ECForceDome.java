package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.ForceDomeBlock;
import com.flameforge.essentialcraft5.blockentity.ForceDomeBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.ForceDomeMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

// EC5 新方块，原作没有。吃 MRU，水平半径内（整根柱子上下）不再自然刷出敌对生物，只在主人自己能动方块的区块里生效；世界里一格不动，只拦刷怪事件。
// 手册进度在第一次开始工作时由代码发；刷怪拦截见 util/ForceDomeIndex。
public final class ECForceDome {

    public static final DeferredBlock<ForceDomeBlock> FORCE_DOME = ECBlocks.register("force_dome",
            () -> new ForceDomeBlock(ECBlocks.machine(MapColor.COLOR_PURPLE, 1F, ECBlocks.legacyResistance(1F, 1F, true))),
            BlockSpec.of((provider, block) -> provider.simpleBlockWithItem(block,
                    provider.models().cubeBottomTop(provider.name(block), provider.tex("block/force_dome_side"),
                            provider.tex("block/voidstone"), provider.tex("block/force_dome_top")))));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ForceDomeBlockEntity>> FORCE_DOME_BE =
            ECBlockEntities.type("force_dome", ForceDomeBlockEntity::new, FORCE_DOME);

    public static final DeferredHolder<MenuType<?>, MenuType<ForceDomeMenu>> FORCE_DOME_MENU =
            ECMenus.register("force_dome", ForceDomeMenu::new);

    // 默认空，#forge:bosses 本来就不拦；给整合包留口子
    public static final TagKey<EntityType<?>> DOME_EXEMPT = TagKey.create(Registries.ENTITY_TYPE, EssentialCraft5.id("dome_exempt"));

    public static final ResourceLocation GUIDE_FORCE_DOME = EssentialCraft5.id("guide/computer/force_dome");
    public static final String GUIDE_CRITERION = "awarded_by_code";

    private ECForceDome() {
    }

    public static void init() {
        ECConfig.machine(ForceDomeBlockEntity.Config::define);
    }
}
