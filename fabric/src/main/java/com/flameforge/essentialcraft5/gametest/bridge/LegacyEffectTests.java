package com.flameforge.essentialcraft5.gametest.bridge;

import com.flameforge.essentialcraft5.registry.ECEffects;
import com.flameforge.essentialcraft5.registry.ECHoannaHazards;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;

@GameTestHolder("essentialcraft5")
@PrefixGameTestTemplate(false)
public final class LegacyEffectTests {
    private LegacyEffectTests() {
    }

    @GameTest(template = "empty")
    public static void milkKeepsEffectOverrides(GameTestHelper helper) {
        try {
            MobEffect.class.getDeclaredMethod("getCurativeItems");
        } catch (NoSuchMethodException e) {
            helper.fail("解药列表缺少类实现：" + e.getMessage());
        }
        var cures = MobEffects.MOVEMENT_SPEED.getCurativeItems();
        helper.assertTrue(cures.size() == 1 && cures.get(0).is(Items.MILK_BUCKET), "牛奶应能解除速度");
        cures.clear();
        helper.assertTrue(MobEffects.MOVEMENT_SPEED.getCurativeItems().size() == 1, "每次查询应返回独立列表");
        helper.assertTrue(ECHoannaHazards.RADIATION.get().getCurativeItems().isEmpty(), "辐射仍然没有解药");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void legacyCorrosionRoundTrip(GameTestHelper helper) {
        CompoundTag tag = new CompoundTag();
        tag.putString("forge:id", "essentialcraft5:corrosion");
        tag.putInt("Id", 0);
        tag.putByte("Amplifier", (byte) 2);
        tag.putInt("Duration", 72000);
        MobEffectInstance effect = MobEffectInstance.load(tag);
        helper.assertTrue(effect != null && effect.getEffect() == ECEffects.CORROSION.get()
                && effect.getAmplifier() == 2 && effect.getDuration() == 72000, "旧档里的腐蚀应按名称读回");
        CompoundTag saved = effect.save(new CompoundTag());
        helper.assertTrue("essentialcraft5:corrosion".equals(saved.getString("forge:id")), "保存时应保留腐蚀的名称");
        saved.putInt("Id", 1);
        MobEffectInstance restored = MobEffectInstance.load(saved);
        helper.assertTrue(restored != null && restored.getEffect() == ECEffects.CORROSION.get(), "数字编号变化不应改成别的效果");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void unnamedVanillaEffectStillLoads(GameTestHelper helper) {
        CompoundTag tag = new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 400, 1).save(new CompoundTag());
        tag.remove("forge:id");
        MobEffectInstance restored = MobEffectInstance.load(tag);
        helper.assertTrue(restored != null && restored.getEffect() == MobEffects.MOVEMENT_SPEED
                && restored.getDuration() == 400 && restored.getAmplifier() == 1, "原版效果仍按数字编号读取");
        helper.succeed();
    }
}
