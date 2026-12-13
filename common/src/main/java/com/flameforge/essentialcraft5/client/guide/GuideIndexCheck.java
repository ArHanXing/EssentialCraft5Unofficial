package com.flameforge.essentialcraft5.client.guide;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.guide.GuideContent.Block;
import com.flameforge.essentialcraft5.client.guide.GuideView.EntryView;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// GuideFormatTests 跑在服务器上，碰不到带 @OnlyIn(CLIENT) 的界面类；这里走界面真用的 GuideView#find 和 GuideSearch#itemNames
// 门关着时这样的物品一个都没有也算问题：说明条件组被删了或者没解析出来，自检什么都没查
@OnlyIn(Dist.CLIENT)
public final class GuideIndexCheck {

    private static final String PORTAL = "general.hoanna.portal_enabled";

    private GuideIndexCheck() {
    }

    // 跑完 setOverride(null)，调用方之前设的覆盖也一起撤掉
    @Nonnull
    public static List<String> runGateClosed() {
        GuideClientConfig.setOverride(Map.of(PORTAL, "false"));
        List<String> problems;
        try {
            problems = check(GuideView.current());
        } catch (RuntimeException e) {
            problems = List.of("自检出错：" + e);
        } finally {
            GuideClientConfig.setOverride(null);
        }
        if (problems.isEmpty()) {
            EssentialCraft5.LOGGER.info("[指南] 条目 items 条件组自检（海纳尔之门关）：通过");
        } else {
            EssentialCraft5.LOGGER.warn("[指南] 条目 items 条件组自检（海纳尔之门关）：{} 处问题", problems.size());
            for (String p : problems.subList(0, Math.min(20, problems.size()))) {
                EssentialCraft5.LOGGER.warn("[指南]   {}", p);
            }
        }
        return problems;
    }

    @Nonnull
    static List<String> check(GuideView view) {
        List<String> problems = new ArrayList<>();
        int filtered = 0;
        for (EntryView ev : view.entryList) {
            Set<ResourceLocation> counted = new HashSet<>(ev.items());
            List<ResourceLocation> left = new ArrayList<>();
            // 条件全当成立时拿到的是这一篇写的全部物品；减去当前配置下算数的，就是被条件组拿掉的
            for (ResourceLocation id : ev.entry.items.visible(c -> true)) {
                if (!counted.contains(id)) {
                    left.add(id);
                }
            }
            if (left.isEmpty()) {
                continue;
            }
            String names = GuideSearch.itemNames(ev);
            for (ResourceLocation id : left) {
                Item item = ForgeRegistries.ITEMS.containsKey(id) ? ForgeRegistries.ITEMS.getValue(id) : null;
                if (item == null || item == Items.AIR) {
                    continue;
                }
                filtered++;
                GuideView.Target target = view.find(item);
                if (target != null && target.entryKey().equals(ev.key) && target.block() < 0) {
                    problems.add("查阅：" + id + " 只在 " + ev.key + " 的条件组里、条件不成立，查阅仍落到这一篇篇首");
                }
                String name = new ItemStack(item).getHoverName().getString();
                if (!name.isEmpty() && names.contains(name) && !drawnByRecipe(ev, id)) {
                    problems.add("搜索：" + ev.key + " 的物品名里仍有条件不成立的 " + id + "（" + name + "）");
                }
            }
        }
        if (filtered == 0) {
            problems.add("没有任何物品被条件组拿掉：条件组被删了或没解析出来，这项自检什么都没查");
        }
        return problems;
    }

    private static boolean drawnByRecipe(EntryView ev, ResourceLocation id) {
        for (Block b : ev.blocks()) {
            if (b.figure instanceof FigureSpec.Recipes recipes && recipes.items().contains(id)) {
                return true;
            }
        }
        return false;
    }
}
