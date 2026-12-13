package com.flameforge.essentialcraft5.gametest.bridge;

import com.flameforge.essentialcraft5.registry.ECEffects;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;

@GameTestHolder("essentialcraft5")
@PrefixGameTestTemplate(false)
public final class EffectStorageTests {
    private EffectStorageTests() {
    }

    @GameTest(template = "empty")
    public static void anchoredEndermanSurvivesSave(GameTestHelper helper) {
        var source = EntityType.ENDERMAN.create(helper.getLevel());
        var restored = EntityType.ENDERMAN.create(helper.getLevel());
        var effect = ECEffects.ANCHORED;
        helper.assertTrue(source.addEffect(new MobEffectInstance(effect, 170, 2)), "末影人应能获得锚定");
        CompoundTag tag = source.saveWithoutId(new CompoundTag());
        restored.load(tag);
        var current = restored.getEffect(effect);
        helper.assertTrue(restored.hasEffect(effect) && current != null && current.is(effect)
                && current.getDuration() == 170 && current.getAmplifier() == 2, "保存重载后应按原效果键取回完整锚定");
        helper.assertTrue(restored.removeEffect(effect) && !restored.hasEffect(effect), "重载后应能按同一个键移除效果");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void effectKeyCodecRoundTrip(GameTestHelper helper) {
        var codec = BuiltInRegistries.MOB_EFFECT.holderByNameCodec();
        var encoded = codec.encodeStart(NbtOps.INSTANCE, ECEffects.CORROSION).getOrThrow();
        var restored = codec.parse(NbtOps.INSTANCE, encoded).getOrThrow();
        helper.assertTrue(restored.value() == ECEffects.CORROSION.get(), "效果引用往返后应当指向同一项");
        helper.succeed();
    }
}
