package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.MatrixRanks;
import com.flameforge.essentialcraft5.client.guide.Figures;
import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.item.attunement.AttunementBonuses;
import com.flameforge.essentialcraft5.item.attunement.AttunementConfig;
import com.flameforge.essentialcraft5.item.attunement.AttunementFamily;
import com.flameforge.essentialcraft5.item.attunement.AttunementStageLines;
import com.flameforge.essentialcraft5.item.attunement.AttunementTooltipFit;
import com.flameforge.essentialcraft5.item.attunement.BattleScars;
import com.flameforge.essentialcraft5.item.attunement.GearGrowthConfig;
import com.flameforge.essentialcraft5.item.attunement.GearStat;
import com.flameforge.essentialcraft5.item.attunement.GearStatSheet;
import com.flameforge.essentialcraft5.player.AttunementBudget;
import com.flameforge.essentialcraft5.recipe.AttunementAscensionRecipe;
import com.flameforge.essentialcraft5.recipe.MagicianTableRecipe;
import com.flameforge.essentialcraft5.registry.ECRecipes;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Map;
import java.util.List;

// 平时收起物品自己的说明，满阶装备在 720p、界面缩放 3 下也放得进屏幕；按住 Shift 全写出来，放不下时同调块让位。
// 阶效果的语言键是 tooltip.<命名空间>.attunement.<家族>.stage_<n>，有这个键才画那一行，由实现阶效果的模块写进自己的语言文件。
// 盔甲、刀剑每阶的属性并进物品自己那条修饰符，原版属性栏只列合计，这里不另写。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class AttunementTooltips {

    private static final String PREFIX = "tooltip.essentialcraft5.attunement.";

    // 收起说明的监听在前、写同调块在后，靠它把「这份提示框收起过」传过去
    private static final ThreadLocal<List<Component>> NOTES_HIDDEN = new ThreadLocal<>();

    @Nullable
    private static Boolean shiftOverride;
    private static int mouseXOverride = -1;

    private AttunementTooltips() {
    }

    public static void setPreview(@Nullable Boolean shift, int mouseX) {
        shiftOverride = shift;
        mouseXOverride = mouseX;
    }

    public static boolean shiftDown() {
        Boolean override = shiftOverride;
        return override != null ? override : Screen.hasShiftDown();
    }

    public static boolean hidesItemNotes(ItemStack stack) {
        AttunementFamily family = AttunementFamily.of(stack);
        return family != null && family.active() && !shiftDown();
    }

    // 调用方写说明前先问，返回 true 就不写；顺带记下这份提示框收起过东西，同调块末尾才提示按 Shift
    public static boolean holdsBackNotes(ItemTooltipEvent event) {
        if (!hidesItemNotes(event.getItemStack())) {
            return false;
        }
        NOTES_HIDDEN.set(event.getToolTip());
        return true;
    }

    // 原版先调 appendHoverText 再发这个事件，只能把说明再算一遍、在提示框里找逐行一样的那一段删掉；排最前，赶在别的监听器动它之前。
    // 找不到（别的模组改过、说明每次算出来不一样）就不收。
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttunementNotesCollapse(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!hidesItemNotes(stack)) {
            return;
        }
        Player player = event.getEntity();
        List<Component> own = new ArrayList<>();
        stack.getItem().appendHoverText(stack, player == null ? null : player.level(), own, event.getFlags());
        if (own.isEmpty()) {
            return;
        }
        List<Component> tooltip = event.getToolTip();
        int at = indexOfRun(tooltip, own);
        if (at < 0) {
            return;
        }
        tooltip.subList(at, at + own.size()).clear();
        NOTES_HIDDEN.set(tooltip);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onAttunementTooltip(ItemTooltipEvent event) {
        List<Component> tooltip = event.getToolTip();
        boolean notesHidden = NOTES_HIDDEN.get() == tooltip;
        NOTES_HIDDEN.remove();
        ItemStack stack = event.getItemStack();
        AttunementFamily family = AttunementFamily.of(stack);
        if (family == null) {
            return;
        }
        boolean shift = shiftDown();
        // 放不下时的让法：按住 Shift 先把同调块压到只剩标题，还不行整块不写，再不行从说明末尾往前截；
        // 不按 Shift 先去掉逐阶效果，再只留标题。
        List<Component> lines = AttunementTooltipFit.fit(lines(stack, family, event.getEntity(), shift, notesHidden), shift,
                extra -> fitsScreen(stack, tooltip, extra));
        if (shift && lines.isEmpty()) {
            truncateNotes(event, stack, tooltip);
        }
        int at = Math.min(1, tooltip.size());
        tooltip.addAll(at, lines);
    }

    // 只截 appendHoverText 那一段，找法同收起时；物品名、附魔、属性行和别处补在末尾的不会被截，找不到就不截
    private static void truncateNotes(ItemTooltipEvent event, ItemStack stack, List<Component> tooltip) {
        if (fitsScreen(stack, tooltip, List.of())) {
            return;
        }
        Player player = event.getEntity();
        List<Component> own = new ArrayList<>();
        stack.getItem().appendHoverText(stack, player == null ? null : player.level(), own, event.getFlags());
        int at = own.isEmpty() ? -1 : indexOfRun(tooltip, own);
        if (at < 0) {
            return;
        }
        AttunementTooltipFit.truncateNotes(tooltip, at, at + own.size(),
                n -> Component.translatable(PREFIX + "notes_more", n).withStyle(ChatFormatting.DARK_GRAY),
                candidate -> fitsScreen(stack, candidate, List.of()));
    }

    private static int indexOfRun(List<Component> tooltip, List<Component> own) {
        return AttunementTooltipFit.indexOfRun(tooltip, own);
    }

    // 照 Forge 的折行估（左右都放不下才按鼠标那一侧的宽度折）：每行 10 像素，上下边框共 8；
    // 原版放不下时只往上推，顶边出屏的几行就看不到了。
    static boolean fitsScreen(ItemStack stack, List<Component> tooltip, List<Component> extra) {
        Minecraft minecraft = Minecraft.getInstance();
        Window window = minecraft.getWindow();
        int screenWidth = window.getGuiScaledWidth();
        int screenHeight = window.getGuiScaledHeight();
        Font font = ForgeHooksClient.getTooltipFont(stack, minecraft.font);
        int mouseX = mouseXOverride >= 0 ? mouseXOverride
                : (int) (minecraft.mouseHandler.xpos() * screenWidth / Math.max(1, window.getScreenWidth()));
        List<Component> all = new ArrayList<>(tooltip.size() + extra.size());
        all.addAll(tooltip);
        all.addAll(extra);
        int width = 0;
        for (Component line : all) {
            width = Math.max(width, font.width(line));
        }
        boolean wrap = false;
        if (mouseX + 12 + width + 4 > screenWidth && mouseX - 16 - width < 4) {
            width = mouseX > screenWidth / 2 ? mouseX - 12 - 8 : screenWidth - 16 - mouseX;
            wrap = true;
        }
        int rows = 0;
        for (Component line : all) {
            rows += wrap && !line.getString().isEmpty() ? Math.max(1, font.split(line, Math.max(1, width)).size()) : 1;
        }
        return rows * 10 + 8 <= screenHeight;
    }

    @Nullable
    private static Component stageEffect(ItemStack stack, String effectPrefix, int n) {
        if (stack.getItem() instanceof AttunementStageLines own) {
            return own.attunementStageLine(stack, n);
        }
        String key = effectPrefix + n;
        return I18n.exists(key) ? Component.translatable(key) : null;
    }

    public static List<Component> lines(ItemStack stack, AttunementFamily family, @Nullable Player player, boolean shift, boolean notesHidden) {
        List<Component> lines = new ArrayList<>();
        int stage = Attunement.stage(stack);
        int max = family.maxStage();
        if (stage < max) {
            lines.add(Component.translatable(PREFIX + "stage", diamonds(stage, max), stage, max).withStyle(ChatFormatting.LIGHT_PURPLE));
            int need = Attunement.need(family, stage);
            int points = Attunement.points(stack);
            lines.add(Component.translatable(points >= need ? PREFIX + "points_full" : PREFIX + "points",
                    Figures.number(points), Figures.number(need)).withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(maxedLine(stack, diamonds(stage, max)));
        }
        String effectPrefix = "tooltip." + family.id().getNamespace() + ".attunement." + family.id().getPath() + ".stage_";
        for (int n = 1; n <= max; n++) {
            Component effect = stageEffect(stack, effectPrefix, n);
            if (effect != null) {
                lines.add(Component.translatable(AttunementTooltipFit.EFFECT_KEY, n, effect)
                        .withStyle(n <= stage ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY));
            }
        }
        lines.addAll(statLines(stack, family, shift));
        if (!family.active()) {
            lines.add(Component.translatable(PREFIX + "disabled").withStyle(ChatFormatting.DARK_GRAY));
            return lines;
        }
        if (stage >= max) {
            if (notesHidden) {
                lines.add(Component.translatable(PREFIX + "shift_notes").withStyle(ChatFormatting.DARK_GRAY));
            }
            return lines;
        }
        if (player != null) {
            float budget = AttunementBudget.get(player, family.kind().budget());
            Component line = switch (AttunementBudget.line(budget, AttunementConfig.budgetCap(), AttunementConfig.budgetPerHour())) {
                case FULL -> Component.translatable(PREFIX + "budget_full", Figures.number((int) budget));
                case STATIC -> Component.translatable(PREFIX + "budget_static", Figures.number((int) budget));
                case FILLING -> Component.translatable(PREFIX + "budget", Figures.number((int) budget), duration(AttunementBudget.secondsToFull(budget)));
            };
            lines.add(line.copy().withStyle(ChatFormatting.DARK_AQUA));
        }
        if (!shift) {
            lines.add(Component.translatable(PREFIX + (notesHidden ? "shift_notes_next" : "shift")).withStyle(ChatFormatting.DARK_GRAY));
            return lines;
        }
        lines.add(Component.translatable(PREFIX + "next", stage + 1).withStyle(ChatFormatting.GOLD));
        int rank = AttunementConfig.requiredRank(stage + 1);
        if (rank > 0) {
            int own = MatrixRanks.get(player);
            lines.add(Component.translatable(PREFIX + "next_rank", rank, own)
                    .withStyle(own >= rank ? ChatFormatting.GREEN : ChatFormatting.RED));
            if (own >= rank && Attunement.rankStamp(stack) < rank) {
                lines.add(Component.translatable(PREFIX + "stamp_hint").withStyle(ChatFormatting.GRAY));
            }
        }
        AttunementAscensionRecipe recipe = findRecipe(stack, family, stage);
        if (recipe == null) {
            lines.add(Component.translatable(PREFIX + "next_unknown").withStyle(ChatFormatting.GRAY));
            return lines;
        }
        lines.add(Component.translatable(PREFIX + "next_corners").withStyle(ChatFormatting.GRAY));
        for (int i = 1; i < MagicianTableRecipe.INPUTS; i++) {
            Ingredient ingredient = recipe.getIngredients().get(i);
            if (ingredient.isEmpty()) {
                continue;
            }
            ItemStack[] options = ingredient.getItems();
            if (options.length == 0) {
                continue;
            }
            MutableComponent name = options[0].getHoverName().copy();
            if (options.length > 1) {
                name = Component.translatable(PREFIX + "any_of", name);
            }
            lines.add(Component.translatable(PREFIX + "corner", name, recipe.countAt(i)).withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable(PREFIX + "next_mru", Figures.number(recipe.getMRU())).withStyle(ChatFormatting.GRAY));
        return lines;
    }

    // 数按服务端同步来的配置现算，和结算共用 GearStatSheet，不要另写一份
    public static List<Component> statLines(ItemStack stack, AttunementFamily family, boolean shift) {
        List<Component> lines = new ArrayList<>();
        int stage = Attunement.stage(stack);
        int max = family.maxStage();
        EnumMap<GearStat, Double> now = GearStatSheet.at(stack, family, stage);
        EnumMap<GearStat, Double> next = stage < max ? GearStatSheet.at(stack, family, stage + 1) : null;
        List<GearStatSheet.Awakening> awakenings = GearStatSheet.awakenings(family);
        boolean weapon = family.kind() == AttunementFamily.Kind.WEAPON;
        boolean any = !now.isEmpty() || (next != null && !next.isEmpty()) || !awakenings.isEmpty();
        if (!any) {
            return lines;
        }
        if (weapon || now.isEmpty()) {
            lines.add(Component.translatable(PREFIX + "gear_stats").withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (weapon) {
            for (Map.Entry<GearStat, Double> entry : now.entrySet()) {
                lines.add(statLine(family, entry.getKey(), entry.getValue()).withStyle(ChatFormatting.WHITE));
            }
        } else if (!now.isEmpty()) {
            // 盔甲的词条少、每条短，拼成一行省地方；武器满阶有五六条，一行一条更清楚
            lines.add(Component.translatable(PREFIX + "gear_stats_line", joinedStats(family, now).withStyle(ChatFormatting.WHITE))
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        for (GearStatSheet.Awakening awakening : awakenings) {
            int unlock = awakening.unlockStage();
            if (unlock > max) {
                continue;
            }
            MutableComponent name = Component.translatable(awakening.key());
            if (stage >= unlock) {
                lines.add(Component.translatable(PREFIX + "awakening", name.withStyle(ChatFormatting.LIGHT_PURPLE),
                        Component.translatable(awakening.key() + ".desc", awakening.args().apply(stack))).withStyle(ChatFormatting.WHITE));
            } else {
                lines.add(Component.translatable(PREFIX + "awakening_locked", unlock, name).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        if (next != null) {
            EnumMap<GearStat, Double> changed = new EnumMap<>(GearStat.class);
            for (Map.Entry<GearStat, Double> entry : next.entrySet()) {
                Double before = now.get(entry.getKey());
                double value = entry.getValue();
                if (before != null && Math.abs(before - value) < 1.0E-9D) {
                    continue;
                }
                changed.put(entry.getKey(), value);
            }
            if (weapon) {
                for (Map.Entry<GearStat, Double> entry : changed.entrySet()) {
                    lines.add(Component.translatable(PREFIX + "stat_new", statLine(family, entry.getKey(), entry.getValue())).withStyle(ChatFormatting.DARK_GRAY));
                }
            } else if (!changed.isEmpty()) {
                lines.add(Component.translatable(PREFIX + "stat_new_line", joinedStats(family, changed)).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        if (shift) {
            // 合计上限平时用不上，放进按住 Shift 和战绩一起看
            boolean blade = weapon && family.line() == AttunementFamily.Line.BLADE;
            if (weapon) {
                // 刀剑属性栏那份同调攻击也在这个上限里（总闸管乘积），说法不同
                lines.add(Component.translatable(PREFIX + (blade ? "pool_caps.blade" : "pool_caps"), AttunementStageLines.percent(GearGrowthConfig.poolMob()),
                        AttunementStageLines.percent(GearGrowthConfig.poolBoss()), AttunementStageLines.percent(GearGrowthConfig.poolPlayer()))
                        .withStyle(ChatFormatting.DARK_GRAY));
            } else {
                lines.add(Component.translatable(PREFIX + "reduction_caps", AttunementStageLines.percent(GearGrowthConfig.reductionCap()),
                        AttunementStageLines.percent(GearGrowthConfig.reductionCapPlayer())).withStyle(ChatFormatting.DARK_GRAY));
            }
            lines.add(Component.translatable(PREFIX + "record", Attunement.bosses(stack),
                    Figures.number((int) Math.min(Integer.MAX_VALUE, Attunement.dealt(stack)))).withStyle(ChatFormatting.GRAY));
            if (weapon) {
                lines.add(Component.translatable(PREFIX + "breakdown").withStyle(ChatFormatting.GRAY));
                if (blade) {
                    lines.add(Component.translatable(PREFIX + "breakdown.attack", AttunementStageLines.percent(AttunementBonuses.bladeAttackFactor(stack) - 1D))
                            .withStyle(ChatFormatting.GRAY));
                } else {
                    lines.add(Component.translatable(PREFIX + "breakdown.stage", AttunementStageLines.percent(now.getOrDefault(GearStat.DAMAGE, 0D)))
                            .withStyle(ChatFormatting.GRAY));
                }
                double scar = GearStatSheet.scarDamage(stack);
                if (scar > 0D) {
                    lines.add(Component.translatable(PREFIX + "breakdown.scar", AttunementStageLines.percent(scar)).withStyle(ChatFormatting.GRAY));
                }
                Double execute = now.get(GearStat.EXECUTE);
                if (execute != null) {
                    lines.add(Component.translatable(PREFIX + "breakdown.execute", AttunementStageLines.percent(execute)).withStyle(ChatFormatting.GRAY));
                }
                lines.add(Component.translatable(PREFIX + "breakdown.pvp", AttunementStageLines.number(AttunementConfig.pvpEffectScale()))
                        .withStyle(ChatFormatting.DARK_GRAY));
            } else if (stage >= max && BattleScars.level(stack) > 0) {
                lines.add(Component.translatable(PREFIX + "breakdown.armor_scar",
                        AttunementStageLines.percent(BattleScars.level(stack) * Math.max(0D, GearGrowthConfig.scarArmorPerLevel()))).withStyle(ChatFormatting.GRAY));
            }
        }
        return lines;
    }

    private static Component maxedLine(ItemStack stack, String diamonds) {
        int top = GearGrowthConfig.scarMaxLevel();
        if (top <= 0) {
            return Component.translatable(PREFIX + "stage_max", diamonds).withStyle(ChatFormatting.LIGHT_PURPLE);
        }
        int level = BattleScars.level(stack);
        if (level >= top) {
            return Component.translatable(PREFIX + "stage_max.scar_full", diamonds).withStyle(ChatFormatting.LIGHT_PURPLE);
        }
        return Component.translatable(PREFIX + "stage_max.scar", diamonds, Figures.number(Attunement.scar(stack)),
                Figures.number((level + 1) * GearGrowthConfig.scarPointsPerLevel())).withStyle(ChatFormatting.LIGHT_PURPLE);
    }

    // 词条键开头留了缩进空格，拼成一行时去掉
    private static MutableComponent joinedStats(AttunementFamily family, Map<GearStat, Double> stats) {
        String separator = I18n.get(PREFIX + "stat_separator");
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<GearStat, Double> entry : stats.entrySet()) {
            if (builder.length() > 0) {
                builder.append(separator);
            }
            builder.append(statLine(family, entry.getKey(), entry.getValue()).getString().strip());
        }
        return Component.literal(builder.toString());
    }

    // 家族有专门说法时用 <键>.<家族路径> 的语言键，比如裁决之刃的冷却写成断罪冷却
    private static MutableComponent statLine(AttunementFamily family, GearStat stat, double value) {
        String own = stat.key() + "." + family.id().getPath();
        String key = I18n.exists(own) ? own : stat.key();
        if (stat == GearStat.EXECUTE) {
            return Component.translatable(key, AttunementStageLines.percent(GearGrowthConfig.executeThreshold()), AttunementStageLines.percent(value));
        }
        return Component.translatable(key, AttunementStageLines.percent(value));
    }

    static String diamonds(int stage, int max) {
        StringBuilder builder = new StringBuilder(max);
        for (int i = 0; i < max; i++) {
            builder.append(i < stage ? '◆' : '◇');
        }
        return builder.toString();
    }

    static Component duration(long seconds) {
        if (seconds >= 3600L) {
            return Component.translatable(PREFIX + "hours", Figures.number(Math.round(seconds / 360F) / 10F));
        }
        return Component.translatable(PREFIX + "minutes", Math.max(1L, (seconds + 59L) / 60L));
    }

    @Nullable
    static AttunementAscensionRecipe findRecipe(ItemStack stack, AttunementFamily family, int stage) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return null;
        }
        EquipmentSlot slot = AttunementFamily.slotOf(stack, family.kind());
        for (MagicianTableRecipe recipe : minecraft.level.getRecipeManager().getAllRecipesFor(ECRecipes.MAGICIAN_TABLE.get())) {
            if (recipe instanceof AttunementAscensionRecipe ascension && ascension.family().equals(family.id())
                    && ascension.fromStage() == stage && (ascension.parts().isEmpty() || ascension.parts().contains(slot))) {
                return ascension;
            }
        }
        return null;
    }
}
