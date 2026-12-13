package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.guide.GuideTextFit;
import com.flameforge.essentialcraft5.config.GuideConfigSnapshot;
import com.flameforge.essentialcraft5.item.ForgedElementalSwordItem;
import com.flameforge.essentialcraft5.item.MRUStaffItem;
import com.flameforge.essentialcraft5.item.VerdictBladeItem;
import com.flameforge.essentialcraft5.item.WindArmorItem;
import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.item.attunement.AttunementStageLines;
import com.flameforge.essentialcraft5.item.attunement.GearGrowthConfig;
import com.flameforge.essentialcraft5.item.ember.EmberKind;
import com.flameforge.essentialcraft5.item.ember.ForgedSwordData;
import com.flameforge.essentialcraft5.item.ember.ForgedSwordData.Element;
import com.flameforge.essentialcraft5.recipe.AttunementAscensionRecipe;
import com.flameforge.essentialcraft5.registry.ECComputer;
import com.flameforge.essentialcraft5.registry.ECEmberForge;
import com.flameforge.essentialcraft5.registry.ECWindGear;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// 测试覆盖值都在同一段同步代码里设、测，在 finally 里置回
@GameTestHolder(EssentialCraft5.MODID)
@PrefixGameTestTemplate(false)
public final class AttunementTextTests {

    private static final String EMPTY = "empty";
    private static final Pattern ADDCFG = Pattern.compile("\\{cfg:([^}]*)}");

    private AttunementTextTests() {
    }

    private static ForgedSwordData data(Element primary, Element secondary, EmberKind a, EmberKind b) {
        List<ResourceLocation> embers = List.of(a.id(), b.id(), a.id(), b.id());
        List<ResourceLocation> foci = List.of(Element.FIRE.focus(), Element.FIRE.focus(), Element.FIRE.focus(), Element.FIRE.focus());
        return new ForgedSwordData(embers, foci, primary, secondary);
    }

    private static ItemStack sword(ItemStack empty, ForgedSwordData data, int stage) {
        ItemStack stack = MRUStaffItem.full(empty.getItem());
        data.writeTo(stack);
        Attunement.set(stack, stage, 0);
        return stack;
    }

    private static List<Component> tooltip(GameTestHelper helper, ItemStack stack) {
        List<Component> lines = new ArrayList<>();
        stack.getItem().appendHoverText(stack, Item.TooltipContext.of(helper.getLevel()), lines, TooltipFlag.NORMAL);
        return lines;
    }

    @Nullable
    private static TranslatableContents find(List<Component> lines, String key) {
        for (Component line : lines) {
            if (line.getContents() instanceof TranslatableContents contents && contents.getKey().equals(key)) {
                return contents;
            }
        }
        return null;
    }

    private static TranslatableContents translatable(@Nullable Object arg, String what) {
        if (arg instanceof Component component && component.getContents() instanceof TranslatableContents contents) {
            return contents;
        }
        throw new AssertionError(what + " 不是可翻译文字：" + arg);
    }

    private static String key(@Nullable Component component) {
        return component != null && component.getContents() instanceof TranslatableContents contents ? contents.getKey() : String.valueOf(component);
    }

    private static List<String> args(@Nullable Component component) {
        List<String> out = new ArrayList<>();
        if (component != null && component.getContents() instanceof TranslatableContents contents) {
            for (Object arg : contents.getArgs()) {
                out.add(String.valueOf(arg));
            }
        }
        return out;
    }

    private static String[] seconds(GameTestHelper helper, ItemStack stack, Element primary, Element secondary) {
        List<Component> lines = tooltip(helper, stack);
        TranslatableContents hit = find(lines, "tooltip.essentialcraft5.forged_elemental_sword.hit_primary");
        TranslatableContents ember = find(lines, "tooltip.essentialcraft5.forged_elemental_sword.hit_target");
        TranslatableContents use = find(lines, "tooltip.essentialcraft5.forged_elemental_sword.use");
        helper.assertTrue(hit != null && ember != null && use != null, "提示框缺命中 / 余烬 / 右键行：" + lines);
        TranslatableContents hitEffect = translatable(hit.getArgs()[1], "命中效果");
        TranslatableContents useEffect = translatable(use.getArgs()[1], "右键效果");
        helper.assertTrue(hitEffect.getKey().endsWith("hit." + primary.id()) && useEffect.getKey().endsWith("use." + secondary.id()),
                "元素键不对：" + hitEffect.getKey() + " / " + useEffect.getKey());
        return new String[]{String.valueOf(hitEffect.getArgs()[0]), String.valueOf(ember.getArgs()[1]), String.valueOf(useEffect.getArgs()[0])};
    }

    private static int duration(LivingEntity entity, Holder<MobEffect> effect) {
        MobEffectInstance instance = entity.getEffect(effect);
        return instance == null ? -1 : instance.getDuration();
    }

    private static int ticks(String seconds) {
        return (int) Math.round(Double.parseDouble(seconds) * 20D);
    }

    private static void expect(List<String> problems, String what, Object expected, Object actual) {
        if (!String.valueOf(expected).equals(String.valueOf(actual))) {
            problems.add(what + " 应为 " + expected + "，实际 " + actual);
        }
    }

    private static void report(GameTestHelper helper, String what, List<String> problems) {
        if (!problems.isEmpty()) {
            helper.fail(what + "：\n" + String.join("\n", problems));
        }
    }

    @GameTest(template = EMPTY)
    public static void forgedSwordTooltipSecondsFollowStage(GameTestHelper helper) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper, UUID.randomUUID(), "text-sword");
        Vec3 at = helper.absoluteVec(new Vec3(0.5D, 1D, 0.5D));
        player.moveTo(at.x, at.y, at.z, 0F, 0F);
        Husk husk = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(2, 1, 2));
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200D);
        husk.setHealth(200F);
        try {
            ForgedSwordData forged = data(Element.EARTH, Element.WATER, EmberKind.COMMON, EmberKind.CORRUPTED);
            ItemStack emberSword = new ItemStack(ECEmberForge.FORGED_ELEMENTAL_SWORD.get());
            ItemStack blade = new ItemStack(ECEmberForge.VERDICT_BLADE.get());
            List<String> problems = new ArrayList<>();
            String[] s0 = seconds(helper, sword(emberSword, forged, 0), Element.EARTH, Element.WATER);
            expect(problems, "0 阶命中", "2", s0[0]);
            expect(problems, "0 阶余烬", "3", s0[1]);
            expect(problems, "0 阶右键", "2.5", s0[2]);
            ItemStack stage2 = sword(emberSword, forged, 2);
            String[] s2 = seconds(helper, stage2, Element.EARTH, Element.WATER);
            expect(problems, "2 阶命中", "4", s2[0]);
            expect(problems, "2 阶余烬", "4.5", s2[1]);
            expect(problems, "2 阶右键", "5", s2[2]);
            String[] b0 = seconds(helper, sword(blade, forged, 0), Element.EARTH, Element.WATER);
            expect(problems, "裁决之刃 0 阶命中", "4", b0[0]);
            expect(problems, "裁决之刃 0 阶余烬", "4.5", b0[1]);
            expect(problems, "裁决之刃 0 阶右键", "5", b0[2]);
            String[] fire = seconds(helper, sword(emberSword, data(Element.FIRE, Element.WATER, EmberKind.COMMON, EmberKind.CORRUPTED), 2),
                    Element.FIRE, Element.WATER);
            expect(problems, "2 阶火主元素", "10", fire[0]);

            ((ForgedElementalSwordItem) stage2.getItem()).hurtEnemy(stage2, husk, player);
            expect(problems, "2 阶打怪的失明刻数", ticks(s2[0]), duration(husk, MobEffects.BLINDNESS));
            expect(problems, "2 阶打怪的虚弱（余烬）刻数", ticks(s2[1]), duration(husk, MobEffects.WEAKNESS));
            helper.assertTrue(ForgedElementalSwordItem.applySecondary(stage2, Element.WATER, player), "2 阶右键没生效");
            expect(problems, "2 阶右键的生命恢复刻数", ticks(s2[2]), duration(player, MobEffects.REGENERATION));
            report(helper, "提示框的秒数", problems);
        } finally {
            husk.discard();
            ForgedElementalSwordItem.Config.setTestStageValues(null);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void swordStageLinesFollowConfig(GameTestHelper helper) {
        ItemStack emberSword = new ItemStack(ECEmberForge.FORGED_ELEMENTAL_SWORD.get());
        ItemStack blade = new ItemStack(ECEmberForge.VERDICT_BLADE.get());
        AttunementStageLines swordLines = (AttunementStageLines) emberSword.getItem();
        AttunementStageLines bladeLines = (AttunementStageLines) blade.getItem();
        List<String> problems = new ArrayList<>();
        expect(problems, "余烬剑 1 阶", List.of("2"), args(swordLines.attunementStageLine(emberSword, 1)));
        expect(problems, "余烬剑 2 阶", List.of("50", "1.5"), args(swordLines.attunementStageLine(emberSword, 2)));
        String[][] verdict = {
                {"4", "60"},
                {"13", "5", "80"},
                {"6", "100", "9.6"},
                {"7", "120", "8.8"},
                {"2", "8", "140", "8"},
        };
        for (int stage = 1; stage <= 5; stage++) {
            Component line = bladeLines.attunementStageLine(blade, stage);
            expect(problems, "裁决之刃 " + stage + " 阶的键", "tooltip.essentialcraft5.attunement.verdict_blade.stage_" + stage, key(line));
            expect(problems, "裁决之刃 " + stage + " 阶", List.of(verdict[stage - 1]), args(line));
        }
        try {
            VerdictBladeItem.Config.Values v = VerdictBladeItem.Config.DEFAULTS;
            VerdictBladeItem.Config.setTestOverrides(withJudgment(v, 0D, v.verdictPercent(), v.verdictCap()));
            String[][] verdictOnly = {{"5", "80"}, {"6", "100"}, {"7", "120"}, {"8", "140"}};
            for (int stage = 2; stage <= 5; stage++) {
                Component line = bladeLines.attunementStageLine(blade, stage);
                expect(problems, "断罪关掉的 " + stage + " 阶的键", "tooltip.essentialcraft5.attunement.verdict_blade.stage_1", key(line));
                expect(problems, "断罪关掉的 " + stage + " 阶", List.of(verdictOnly[stage - 2]), args(line));
            }
            VerdictBladeItem.Config.setTestOverrides(new VerdictBladeItem.Config.Values(v.traitMultiplier(), v.verdictPercent(),
                    v.verdictPercentStage(), 0D, 0D, v.verdictMru(), v.verdictPvpPercent(), v.chargeTicks(), v.radius(), v.maxTargets(),
                    v.damageMultiplier(), v.judgmentMru(), v.cooldown(), v.cooldownStage(), v.bisectTicks()));
            helper.assertTrue(bladeLines.attunementStageLine(blade, 1) == null, "裁断关掉，1 阶那一行应该不写");
            expect(problems, "裁断关掉的 2 阶", "tooltip.essentialcraft5.attunement.verdict_blade.stage_2.judgment_only",
                    key(bladeLines.attunementStageLine(blade, 2)));
            expect(problems, "裁断关掉的 4 阶", List.of("8.8"), args(bladeLines.attunementStageLine(blade, 4)));
            expect(problems, "裁断关掉的 5 阶", List.of("2", "8"), args(bladeLines.attunementStageLine(blade, 5)));
            VerdictBladeItem.Config.setTestOverrides(withJudgment(v, 0D, v.verdictPercent(), 0D));
            helper.assertTrue(bladeLines.attunementStageLine(blade, 3) == null, "裁断、断罪都关了，3 阶那一行应该不写");
        } finally {
            VerdictBladeItem.Config.setTestOverrides(null);
        }
        try {
            ForgedElementalSwordItem.Config.setTestStageValues(new ForgedElementalSwordItem.Config.StageValues(3D, 0D, 2D));
            expect(problems, "改成 ×3 的余烬剑 1 阶", List.of("3"), args(swordLines.attunementStageLine(emberSword, 1)));
            Component free = swordLines.attunementStageLine(emberSword, 2);
            expect(problems, "花费填 0 的余烬剑 2 阶的键", "tooltip.essentialcraft5.attunement.ember_sword.stage_2.free", key(free));
            expect(problems, "花费填 0 的余烬剑 2 阶", List.of("2"), args(free));
            String[] seconds = seconds(helper, sword(blade, data(Element.EARTH, Element.WATER, EmberKind.COMMON, EmberKind.CORRUPTED), 0),
                    Element.EARTH, Element.WATER);
            expect(problems, "×3 时裁决之刃的命中秒数", "6", seconds[0]);
            expect(problems, "×2 时裁决之刃的余烬秒数", "6", seconds[1]);
        } finally {
            ForgedElementalSwordItem.Config.setTestStageValues(null);
        }
        report(helper, "剑的阶效果行", problems);
        helper.succeed();
    }

    // 上限每阶增量跟着上限一起填 0 时才算关掉裁断
    private static VerdictBladeItem.Config.Values withJudgment(VerdictBladeItem.Config.Values v, double damageMultiplier, double percent, double cap) {
        return new VerdictBladeItem.Config.Values(v.traitMultiplier(), percent, v.verdictPercentStage(), cap, cap > 0D ? v.verdictCapStage() : 0D,
                v.verdictMru(), v.verdictPvpPercent(), v.chargeTicks(), v.radius(), v.maxTargets(), damageMultiplier, v.judgmentMru(),
                v.cooldown(), v.cooldownStage(), v.bisectTicks());
    }

    @GameTest(template = EMPTY)
    public static void computerStageLinesFollowConfig(GameTestHelper helper) {
        ItemStack chest = new ItemStack(ECComputer.COMPUTER_CHESTPLATE.get());
        AttunementStageLines lines = (AttunementStageLines) chest.getItem();
        List<String> problems = new ArrayList<>();
        String[][] expected = {
                {"225"},
                {"2"},
                {"6", "1.5"},
                {"200", "50", "3"},
                {"25", "1", "38.25"},
        };
        for (int stage = 1; stage <= 5; stage++) {
            Component line = lines.attunementStageLine(chest, stage);
            expect(problems, stage + " 阶的键", "tooltip.essentialcraft5.attunement.computer_armor.stage_" + stage, key(line));
            expect(problems, stage + " 阶", List.of(expected[stage - 1]), args(line));
        }
        helper.assertTrue(lines.attunementStageLine(chest, 6) == null, "没有 6 阶");
        try {
            ECComputer.Config.setAttunedTestOverrides(ECComputer.Config.ATTUNED_DEFAULTS.toBuilder().overload(0.5D, 40, 2400).build());
            GearGrowthConfig.setTestOverride("computer_armor.overload_cooldown", 2400);
            expect(problems, "改过的 5 阶", List.of("50", "2", "102"), args(lines.attunementStageLine(chest, 5)));
        } finally {
            ECComputer.Config.setAttunedTestOverrides(null);
            GearGrowthConfig.clearTestOverrides();
        }
        report(helper, "宅男的阶效果行", problems);
        helper.succeed();
    }

    private static ECWindGear.Config.Values wind(boolean deflect, List<Integer> jumps, double sprint, int tailwind) {
        ECWindGear.Config.Values d = ECWindGear.Config.DEFAULTS;
        return new ECWindGear.Config.Values(deflect, d.deflectCooldownTicks(), jumps, d.airJumpVelocity(), d.fallDamageMultiplier(), sprint,
                tailwind, d.tailwindSpeedBonus(), d.tailwindAttackSpeedBonus());
    }

    private static List<String> keys(List<Component> lines) {
        List<String> out = new ArrayList<>();
        for (Component line : lines) {
            out.add(key(line));
        }
        return out;
    }

    @GameTest(template = EMPTY)
    public static void windArmorLinesFollowStage(GameTestHelper helper) {
        ItemStack chest = new ItemStack(ECWindGear.WIND_CHESTPLATE.get());
        WindArmorItem item = (WindArmorItem) chest.getItem();
        List<String> problems = new ArrayList<>();
        List<Component> stage3 = new ArrayList<>();
        WindArmorItem.setLines(stage3, 3);
        expect(problems, "3 阶标题", "tooltip.essentialcraft5.wind_armor.set_stage", key(stage3.get(0)));
        expect(problems, "3 阶标题的阶数", List.of("3"), args(stage3.get(0)));
        expect(problems, "3 阶偏转", List.of("2"), args(stage3.get(1)));
        expect(problems, "3 阶空中跳", List.of("2"), args(stage3.get(2)));
        List<Component> stage0 = new ArrayList<>();
        WindArmorItem.setLines(stage0, 0);
        expect(problems, "0 阶标题", "tooltip.essentialcraft5.wind_armor.set", key(stage0.get(0)));
        expect(problems, "0 阶偏转", List.of("6"), args(stage0.get(1)));
        expect(problems, "0 阶空中跳", List.of("1"), args(stage0.get(2)));

        expect(problems, "1 阶", List.of("4"), args(item.attunementStageLine(chest, 1)));
        expect(problems, "2 阶", List.of("2", "10"), args(item.attunementStageLine(chest, 2)));
        expect(problems, "3 阶", List.of("2", "1", "20", "10"), args(item.attunementStageLine(chest, 3)));
        try {
            ECWindGear.Config.setTestOverrides(wind(true, List.of(0), 0.1D, 20));
            List<Component> noJumps = new ArrayList<>();
            WindArmorItem.setLines(noJumps, 2);
            helper.assertFalse(keys(noJumps).contains("tooltip.essentialcraft5.wind_armor.set.air_jump"), "空中跳填 0 还写了空中跳：" + keys(noJumps));
            expect(problems, "空中跳填 0 的 2 阶", "tooltip.essentialcraft5.attunement.wind_armor.stage_2.sprint", key(item.attunementStageLine(chest, 2)));
            ECWindGear.Config.setTestOverrides(wind(true, List.of(0), 0D, 20));
            helper.assertTrue(item.attunementStageLine(chest, 2) == null, "空中跳、疾跑都关了，2 阶那一行应该不写");
            ECWindGear.Config.setTestOverrides(wind(false, ECWindGear.Config.DEFAULT_AIR_JUMPS, 0.1D, 20));
            expect(problems, "偏转关掉的 1 阶", "tooltip.essentialcraft5.attunement.wind_armor.stage_1.no_deflect", key(item.attunementStageLine(chest, 1)));
            helper.assertTrue(item.attunementStageLine(chest, 3) == null, "偏转关了，3 阶（偏转间隔和顺风）那一行应该不写");
            ECWindGear.Config.setTestOverrides(wind(true, ECWindGear.Config.DEFAULT_AIR_JUMPS, 0.1D, 0));
            expect(problems, "顺风关掉的 3 阶", "tooltip.essentialcraft5.attunement.wind_armor.stage_3.no_tailwind", key(item.attunementStageLine(chest, 3)));
            // 偏转间隔填 0 = 每一颗都偏开，「每 0 秒」读不通，换句（同「四件穿齐」那段的 deflect_all）
            ECWindGear.Config.Values d = ECWindGear.Config.DEFAULTS;
            ECWindGear.Config.setTestOverrides(new ECWindGear.Config.Values(true, List.of(0), d.airJumps(), d.airJumpVelocity(),
                    d.fallDamageMultiplier(), d.sprintSpeedBonus(), d.tailwindTicks(), d.tailwindSpeedBonus(), d.tailwindAttackSpeedBonus()));
            expect(problems, "间隔 0 的 1 阶", "tooltip.essentialcraft5.attunement.wind_armor.stage_1.deflect_all", key(item.attunementStageLine(chest, 1)));
            Component allStage3 = item.attunementStageLine(chest, 3);
            expect(problems, "间隔 0 的 3 阶", "tooltip.essentialcraft5.attunement.wind_armor.stage_3.deflect_all", key(allStage3));
            expect(problems, "间隔 0 的 3 阶顺风", List.of("1", "20", "10"), args(allStage3));
            ECWindGear.Config.setTestOverrides(new ECWindGear.Config.Values(true, List.of(0), d.airJumps(), d.airJumpVelocity(),
                    d.fallDamageMultiplier(), d.sprintSpeedBonus(), 0, d.tailwindSpeedBonus(), d.tailwindAttackSpeedBonus()));
            expect(problems, "间隔 0、顺风关掉的 3 阶", "tooltip.essentialcraft5.attunement.wind_armor.stage_3.deflect_all_no_tailwind",
                    key(item.attunementStageLine(chest, 3)));
        } finally {
            ECWindGear.Config.setTestOverrides(null);
        }
        report(helper, "风之护甲的提示", problems);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void attunementBlockYieldsWhenTooTall(GameTestHelper helper) {
        Component title = Component.literal("同调 满阶");
        List<Component> block = new ArrayList<>();
        block.add(title);
        for (int n = 1; n <= 5; n++) {
            block.add(Component.translatable(com.flameforge.essentialcraft5.item.attunement.AttunementTooltipFit.EFFECT_KEY, n, Component.literal("效果" + n)));
        }
        Component stats = Component.translatable("tooltip.essentialcraft5.attunement.gear_stats");
        Component awakening = Component.literal("觉醒");
        Component hint = Component.translatable("tooltip.essentialcraft5.attunement.shift_notes");
        block.addAll(List.of(stats, awakening, hint));
        List<String> problems = new ArrayList<>();
        // fits：原有提示框 15 行，屏幕放得下 max 行
        java.util.function.IntFunction<java.util.function.Predicate<List<Component>>> screen = max -> extra -> 15 + extra.size() <= max;
        expect(problems, "放得下原样", block, com.flameforge.essentialcraft5.item.attunement.AttunementTooltipFit.fit(block, false, screen.apply(24)));
        expect(problems, "不按 Shift 差一行：去逐阶效果", List.of(title, stats, awakening, hint),
                com.flameforge.essentialcraft5.item.attunement.AttunementTooltipFit.fit(block, false, screen.apply(23)));
        expect(problems, "不按 Shift 去了还不够：只留标题", List.of(title),
                com.flameforge.essentialcraft5.item.attunement.AttunementTooltipFit.fit(block, false, screen.apply(17)));
        expect(problems, "标题都放不下：整块不写", List.of(),
                com.flameforge.essentialcraft5.item.attunement.AttunementTooltipFit.fit(block, false, screen.apply(15)));
        expect(problems, "按住 Shift 差一行：只留标题", List.of(title),
                com.flameforge.essentialcraft5.item.attunement.AttunementTooltipFit.fit(block, true, screen.apply(23)));
        report(helper, "同调块让行", problems);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void attunementNotesTruncateWhenTooTall(GameTestHelper helper) {
        java.util.function.Supplier<List<Component>> tooltip = () -> {
            List<Component> list = new ArrayList<>();
            list.add(Component.literal("名字"));
            for (int i = 1; i <= 10; i++) {
                list.add(Component.literal("说明" + i));
            }
            list.add(Component.literal("锋利 V"));
            list.add(Component.literal(""));
            list.add(Component.literal("在主手时："));
            list.add(Component.literal("攻击伤害"));
            return list;
        };
        java.util.function.IntFunction<Component> more = n -> Component.translatable("tooltip.essentialcraft5.attunement.notes_more", n);
        java.util.function.IntFunction<java.util.function.Predicate<List<Component>>> screen = max -> lines -> lines.size() <= max;
        List<String> problems = new ArrayList<>();

        List<Component> fits = tooltip.get();
        expect(problems, "放得下不截（去掉行数）", 0,
                com.flameforge.essentialcraft5.item.attunement.AttunementTooltipFit.truncateNotes(fits, 1, 11, more, screen.apply(15)));
        expect(problems, "放得下不截（行数）", 15, fits.size());

        // 屏幕放 12 行：15 行要少 3 行，截 4 行说明、补一行「还有 4 行」
        List<Component> cut = tooltip.get();
        expect(problems, "差 3 行截几行", 4,
                com.flameforge.essentialcraft5.item.attunement.AttunementTooltipFit.truncateNotes(cut, 1, 11, more, screen.apply(12)));
        expect(problems, "截后行数", 12, cut.size());
        expect(problems, "名字不动", "名字", cut.get(0).getString());
        expect(problems, "说明从末尾截，前面的留着", "说明6", cut.get(6).getString());
        expect(problems, "末尾补「还有 N 行」", "tooltip.essentialcraft5.attunement.notes_more[4]",
                cut.get(7).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                        ? t.getKey() + java.util.Arrays.toString(t.getArgs()) : cut.get(7).getString());
        expect(problems, "附魔行、属性行不动", "锋利 V|在主手时：|攻击伤害",
                cut.get(8).getString() + "|" + cut.get(10).getString() + "|" + cut.get(11).getString());

        // 屏幕只放 3 行：说明全截了也放不下，只截说明（10 行），剩名字、「还有 10 行」、附魔行和属性行
        List<Component> all = tooltip.get();
        expect(problems, "放不下时说明全截", 10,
                com.flameforge.essentialcraft5.item.attunement.AttunementTooltipFit.truncateNotes(all, 1, 11, more, screen.apply(3)));
        expect(problems, "全截后行数", 6, all.size());
        expect(problems, "全截后附魔行还在", "锋利 V", all.get(2).getString());

        List<Component> none = tooltip.get();
        expect(problems, "没有说明不动", 0,
                com.flameforge.essentialcraft5.item.attunement.AttunementTooltipFit.truncateNotes(none, 1, 1, more, screen.apply(3)));
        report(helper, "物品说明截断", problems);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void attunementNotesTruncateWithMergedMruLine(GameTestHelper helper) {
        Component mruLine = Component.translatable("tooltip.essentialcraft5.mru", 100, 1000);
        List<Component> own = new ArrayList<>();
        own.add(Component.literal("护盾说明"));
        own.add(mruLine);
        for (int i = 1; i <= 8; i++) {
            own.add(Component.literal("说明" + i));
        }
        List<Component> tooltip = new ArrayList<>();
        tooltip.add(Component.literal("名字"));
        tooltip.addAll(own);
        tooltip.add(Component.literal("在身上时："));
        tooltip.add(Component.literal("护甲"));
        tooltip.set(2, Component.translatable("tooltip.essentialcraft5.armor_charge.with_mru", mruLine.copy(), 20, "12")
                .copy().withStyle(mruLine.getStyle()));
        List<String> problems = new ArrayList<>();
        int at = com.flameforge.essentialcraft5.item.attunement.AttunementTooltipFit.indexOfRun(tooltip, own);
        expect(problems, "MRU 行被换过仍找得到说明段", 1, at);
        java.util.function.IntFunction<Component> more = n -> Component.translatable("tooltip.essentialcraft5.attunement.notes_more", n);
        int removed = com.flameforge.essentialcraft5.item.attunement.AttunementTooltipFit.truncateNotes(tooltip, at, at + own.size(),
                more, lines -> lines.size() <= 8);
        expect(problems, "13 行放 8 行：截 6 行说明", 6, removed);
        expect(problems, "截后行数", 8, tooltip.size());
        expect(problems, "合并后的 MRU 行留着", "tooltip.essentialcraft5.armor_charge.with_mru",
                tooltip.get(2).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t ? t.getKey() : "");
        expect(problems, "属性行不动", "护甲", tooltip.get(tooltip.size() - 1).getString());

        List<Component> changed = new ArrayList<>();
        changed.add(Component.literal("名字"));
        changed.addAll(own);
        changed.set(3, Component.literal("别的文字"));
        expect(problems, "别的行对不上照旧找不到", -1,
                com.flameforge.essentialcraft5.item.attunement.AttunementTooltipFit.indexOfRun(changed, own));
        report(helper, "MRU 行合并后截断", problems);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void ascensionRankNoteForReforging(GameTestHelper helper) {
        Recipe<?> promotion = helper.getLevel().getRecipeManager().byKey(EssentialCraft5.id("attunement/verdict_promotion")).map(RecipeHolder::value).orElse(null);
        Recipe<?> stageUp = helper.getLevel().getRecipeManager().byKey(EssentialCraft5.id("attunement/ember_sword_1")).map(RecipeHolder::value).orElse(null);
        helper.assertTrue(promotion instanceof AttunementAscensionRecipe && stageUp instanceof AttunementAscensionRecipe,
                "找不到升格 / 升阶配方：" + promotion + " / " + stageUp);
        AttunementAscensionRecipe reforge = (AttunementAscensionRecipe) promotion;
        AttunementAscensionRecipe plain = (AttunementAscensionRecipe) stageUp;
        List<String> problems = new ArrayList<>();
        int reforgeRank = reforge.requiredRank();
        if (reforgeRank > 0) {
            expect(problems, "升格的键", "guide.essentialcraft5.recipe.attunement.rank_promote", key(reforge.rankNote()));
            expect(problems, "升格的参数", List.of(String.valueOf(reforgeRank)), args(reforge.rankNote()));
        } else {
            helper.assertTrue(reforge.rankNote() == null, "矩阵阶关着时升格配方不该写阶要求");
        }
        int plainRank = plain.requiredRank();
        if (plainRank > 0) {
            expect(problems, "普通升阶的键", "guide.essentialcraft5.recipe.attunement.rank", key(plain.rankNote()));
            expect(problems, "普通升阶的参数", List.of(String.valueOf(plain.toStage()), String.valueOf(plainRank)), args(plain.rankNote()));
        }
        report(helper, "配方图的矩阵阶说明", problems);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void guideTextFitsNarrowPlaces(GameTestHelper helper) {
        helper.assertTrue(GuideTextFit.fitsBetweenCorners(19) && GuideTextFit.fitsBetweenCorners(20), "中文「2 阶 · 满」约 19 像素，应该放得下");
        helper.assertFalse(GuideTextFit.fitsBetweenCorners(21) || GuideTextFit.fitsBetweenCorners(35), "英文 Stage 2 · full 约 35 像素，应该挪下去");
        java.util.function.ToIntFunction<String> width = s -> s.codePointCount(0, s.length()) * 6;
        List<String> problems = new ArrayList<>();
        expect(problems, "放得下", "Contents", GuideTextFit.clip("Contents", 48, width));
        String clipped = GuideTextFit.clip("Contents", 30, width);
        expect(problems, "截断", "Cont" + GuideTextFit.ELLIPSIS, clipped);
        helper.assertTrue(width.applyAsInt(clipped) <= 30, "截完还超宽：" + clipped);
        expect(problems, "截掉尾巴的空格", "目" + GuideTextFit.ELLIPSIS, GuideTextFit.clip("目 录表", 18, width));
        expect(problems, "省略号都放不下", "", GuideTextFit.clip("Contents", 5, width));
        report(helper, "手册窄处放字", problems);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void guideVerdictTableFollowsConfig(GameTestHelper helper) {
        Map<String, String> snapshot = GuideConfigSnapshot.capture();
        List<String> problems = new ArrayList<>();
        for (String language : List.of("zh_cn", "en_us")) {
            String text = guideFile(language, "attunement.json");
            Matcher m = ADDCFG.matcher(text);
            List<String> tokens = new ArrayList<>();
            while (m.find()) {
                String token = m.group(1);
                for (String part : token.split("\\|")) {
                    if (part.startsWith("addcfg:") && !isNumber(snapshot.get(part.substring(7)))) {
                        problems.add(language + "：{cfg:" + token + "} 加的 " + part.substring(7) + " 不是数字配置");
                    }
                }
                if (token.startsWith("general.verdict_blade.") || token.startsWith("general.gear_growth.verdict_blade.")) {
                    tokens.add(token);
                }
            }
            for (String[] row : new String[][]{
                    {"general.gear_growth.verdict_blade.percent_per_stage|mul:1|addcfg:general.verdict_blade.verdict.percent|pctv", "4"},
                    {"general.gear_growth.verdict_blade.percent_per_stage|mul:5|addcfg:general.verdict_blade.verdict.percent|pctv", "8"},
                    {"general.gear_growth.verdict_blade.cap_per_stage|mul:1|addcfg:general.verdict_blade.verdict.cap", "60"},
                    {"general.gear_growth.verdict_blade.cap_per_stage|mul:5|addcfg:general.verdict_blade.verdict.cap", "140"},
                    {"general.verdict_blade.judgment.cooldown_per_stage|mul:-2|addcfg:general.verdict_blade.judgment.cooldown|max:0|sec", "260"},
                    {"general.verdict_blade.verdict.percent|mul:0.2", "0.6"},
            }) {
                if (!tokens.contains(row[0])) {
                    problems.add(language + "：阶表里找不到 {cfg:" + row[0] + "}");
                    continue;
                }
                double value = evaluate(row[0], snapshot);
                if (Math.abs(value - Double.parseDouble(row[1])) > 1e-6) {
                    problems.add(language + "：{cfg:" + row[0] + "} 默认算出 " + value + "，应为 " + row[1]);
                }
            }
        }
        report(helper, "手册裁决之刃阶表", problems);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void budgetLineEnglishCountsAnyNumber(GameTestHelper helper) {
        String lang = langFile("en_us.json");
        for (String key : List.of("tooltip.essentialcraft5.attunement.budget", "tooltip.essentialcraft5.attunement.budget_static")) {
            JsonElement value = JsonParser.parseString(lang).getAsJsonObject().get(key);
            helper.assertTrue(value != null, "en_us 没有 " + key);
            String text = value.getAsString();
            helper.assertFalse(text.contains("%s more points") || text.contains("%s points"), key + " 写成了「" + text + "」，预算为 1 时单复数不对");
        }
        helper.succeed();
    }

    private static String guideFile(String language, String file) {
        return read(ModList.get().getModFileById(EssentialCraft5.MODID).getFile().findResource("assets", EssentialCraft5.MODID, "guide", language, file));
    }

    private static String langFile(String file) {
        return read(ModList.get().getModFileById(EssentialCraft5.MODID).getFile().findResource("assets", EssentialCraft5.MODID, "lang", file));
    }

    private static String read(Path path) {
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError("读不了 " + path + "：" + e);
        }
    }

    private static boolean isNumber(@Nullable String value) {
        if (value == null) {
            return false;
        }
        try {
            Double.parseDouble(value);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    // 只管这里用到的 mul / add / min / max / addcfg，显示格式不管
    private static double evaluate(String token, Map<String, String> snapshot) {
        String[] parts = token.split("\\|");
        double v = Double.parseDouble(snapshot.get(parts[0]));
        for (int i = 1; i < parts.length; i++) {
            String p = parts[i];
            int colon = p.indexOf(':');
            if (colon < 0) {
                continue;
            }
            String op = p.substring(0, colon);
            String arg = p.substring(colon + 1);
            switch (op) {
                case "addcfg" -> v += Double.parseDouble(snapshot.get(arg));
                case "mul" -> v *= Double.parseDouble(arg);
                case "add" -> v += Double.parseDouble(arg);
                case "min" -> v = Math.min(v, Double.parseDouble(arg));
                case "max" -> v = Math.max(v, Double.parseDouble(arg));
                default -> throw new AssertionError("测试没照抄的运算 " + op);
            }
        }
        return v;
    }
}
