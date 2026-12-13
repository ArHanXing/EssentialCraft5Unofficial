package com.flameforge.essentialcraft5.mixin.legacy;

import com.flameforge.essentialcraft5.data.LegacyEntityTypes;
import com.mojang.datafixers.DSL;
import com.mojang.datafixers.schemas.Schema;
import com.mojang.datafixers.types.templates.TypeTemplate;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.util.datafix.schemas.V1460;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.function.Supplier;

/**
 * 升级器不认识的实体 id 会让整个实体区块读不进类型系统，同一区块里所有实体（连原版的展示框、掉落物）都原样跳过。
 * 按普通怪物（手持、盔甲两个物品列表）登记进来，之后的版本都继承这张表
 */
@Mixin(V1460.class)
public abstract class V1460Mixin {

    @Inject(method = "registerEntities", at = @At("RETURN"))
    private void ec5$entities(Schema schema, CallbackInfoReturnable<Map<String, Supplier<TypeTemplate>>> cir) {
        Map<String, Supplier<TypeTemplate>> map = cir.getReturnValue();
        for (String id : LegacyEntityTypes.IDS) {
            schema.register(map, id, () -> DSL.optionalFields(
                    "ArmorItems", DSL.list(References.ITEM_STACK.in(schema)),
                    "HandItems", DSL.list(References.ITEM_STACK.in(schema))));
        }
    }
}
