package com.flameforge.essentialcraft5.gametest.bridge;

import com.flameforge.essentialcraft5.registry.ECEffects;
import com.flameforge.essentialcraft5.registry.ECHoannaHazards;
import com.flameforge.essentialcraft5.shim.common.EffectCure;
import com.flameforge.essentialcraft5.shim.common.EffectCures;
import com.flameforge.essentialcraft5.shim.common.extensions.IMobEffectExtension;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

@GameTestHolder("essentialcraft5")
@PrefixGameTestTemplate(false)
public final class LegacyEffectTests {
    private LegacyEffectTests() {
    }

    @GameTest(template = "empty")
    public static void isolatedEffectCures(GameTestHelper helper) {
        helper.assertFalse(Arrays.stream(IMobEffectExtension.class.getMethods())
                .anyMatch(method -> method.getName().equals("fillEffectCures")), "解药扩展不能占用通用入口");
        checkCures(helper, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200), EffectCures.DEFAULT_CURES);
        checkCures(helper, new MobEffectInstance(MobEffects.POISON, 200),
                Set.of(EffectCures.MILK, EffectCures.HONEY, EffectCures.PROTECTED_BY_TOTEM));
        checkCures(helper, new MobEffectInstance(ECHoannaHazards.RADIATION, 200),
                Set.of(EffectCures.PROTECTED_BY_TOTEM));
        helper.succeed();
    }

    private static void checkCures(GameTestHelper helper, MobEffectInstance effect, Set<EffectCure> expected) {
        Set<EffectCure> actual = new HashSet<>();
        effect.getEffect().value().ec5$fillEffectCures(actual, effect);
        helper.assertTrue(actual.equals(expected), "效果的解药不匹配 " + effect + " " + actual);
    }

    @GameTest(template = "empty")
    public static void legacyCorrosionRoundTrip(GameTestHelper helper) {
        CompoundTag tag = new CompoundTag();
        tag.putString("forge:id", "essentialcraft5:corrosion");
        tag.putByte("amplifier", (byte) 2);
        tag.putInt("duration", 72000);
        MobEffectInstance effect = MobEffectInstance.load(tag);
        helper.assertTrue(effect != null && effect.is(ECEffects.CORROSION) && effect.getAmplifier() == 2
                && effect.getDuration() == 72000, "升级后的旧档仍应读回腐蚀");
        helper.assertTrue(!tag.contains("id"), "旧数据仍保留原值");
        CompoundTag saved = (CompoundTag) effect.save();
        helper.assertTrue("essentialcraft5:corrosion".equals(saved.getString("id")), "新存档应写入标准效果名");
        MobEffectInstance restored = MobEffectInstance.load(saved);
        helper.assertTrue(restored != null && restored.is(ECEffects.CORROSION), "第二次读取也能识别腐蚀");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void currentEffectNameWins(GameTestHelper helper) {
        CompoundTag tag = (CompoundTag) new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 400, 1).save();
        tag.putString("forge:id", "essentialcraft5:corrosion");
        MobEffectInstance restored = MobEffectInstance.load(tag);
        helper.assertTrue(restored != null && restored.is(MobEffects.MOVEMENT_SPEED)
                && restored.getDuration() == 400 && restored.getAmplifier() == 1, "旧字段不能覆盖新档里已有的效果名");
        helper.succeed();
    }
}
