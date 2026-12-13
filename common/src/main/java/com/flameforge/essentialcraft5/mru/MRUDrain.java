package com.flameforge.essentialcraft5.mru;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IMRUHandlerItem;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.compat.curio.CurioSeal;
import com.flameforge.essentialcraft5.matrix.MatrixPool;
import com.flameforge.essentialcraft5.matrix.MatrixResonance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

// 扣费顺序：饰品栏 → 盔甲 → 背包 → 副手的储存物品，再矩阵容量，最后物品自己存的；凑够才扣，创造模式不扣。
// 收集储存物品只有 storages 这一份，canAfford、预算和扣费都走它，加跳过规则别的花费一起生效。
// 护盾扣费不打魔力相性的折扣，免得和同调阶的降价叠到每点 160；护盾的同调新覆盖面扣电不认无尽 MRU 晶体。
// 无尽 MRU 晶体被 general.baubles.disabled 列进去时，不论放在哪都不算储存物品。
public final class MRUDrain {

    private MRUDrain() {
    }

    public static boolean playerUseMRU(Player player, ItemStack stack, int amount) {
        return playerUseMRU(player, stack, amount, false);
    }

    // skipCurios 给付了钱就会封住自己饰品栏的花费用：从第一次就不算饰品栏，才不会这一秒付得起、下一秒付不起来回跳。
    public static boolean playerUseMRU(Player player, ItemStack stack, int amount, boolean skipCurios) {
        return pay(player, stack, discounted(player, amount), skipCurios, false);
    }

    // 按原价扣，护盾盔甲的护盾扣费不打魔力相性的折扣
    public static boolean playerUseMRUExact(Player player, ItemStack stack, int amount) {
        return pay(player, stack, amount, false, false);
    }

    /**
     * 护盾盔甲替护盾扣 amount MRU（item/armor/MRUShield）：按原价（不打魔力相性的折扣），顺序同 {@link #playerUseMRU}；
     * finiteOnly 时身上的无尽 MRU 晶体不算（同调新覆盖面不从它扣），只认别的储存物品、矩阵容量和这件自己的。amount ≤ 0 恒为 true。
     */
    public static boolean payShield(Player player, ItemStack own, int amount, boolean finiteOnly) {
        return amount <= 0 || pay(player, own, amount, false, finiteOnly);
    }

    private static boolean pay(Player player, ItemStack stack, int amount, boolean skipCurios, boolean finiteOnly) {
        if (tryDrainFromStorages(player, amount, skipCurios, finiteOnly)) {
            return true;
        }
        IMRUHandlerItem own = stack.getCapability(ECCapabilities.MRU_ITEM).orElse(null);
        if (own != null && own.getMRU() >= amount) {
            own.extractMRU(amount, true);
            return true;
        }
        return false;
    }

    /**
     * 打过魔力相性折扣的花费：amount × {@code MatrixResonance.costMultiplier(player)}，向上取整（小额花费不会折成 0）。
     * amount ≤ 0 原样返回；倍数不是 (0, 1] 里的数时按 1 算。
     */
    public static int discounted(Player player, int amount) {
        if (amount <= 0) {
            return amount;
        }
        double multiplier = MatrixResonance.costMultiplier(player);
        if (!(multiplier > 0D) || multiplier >= 1D) {
            return amount;
        }
        return (int) Math.max(1L, (long) Math.ceil(amount * multiplier));
    }

    // playerUseMRU 的只读版本，判断必须和它一致
    public static boolean canAfford(Player player, ItemStack own, int amount) {
        return canAfford(player, own, amount, false);
    }

    public static boolean canAfford(Player player, ItemStack own, int amount, boolean skipCurios) {
        if (player.getAbilities().instabuild) {
            return true;
        }
        int cost = discounted(player, amount);
        if (totalStored(storages(player, skipCurios)) + MatrixPool.available(player) >= Math.abs(cost)) {
            return true;
        }
        IMRUHandlerItem handler = own.getCapability(ECCapabilities.MRU_ITEM).orElse(null);
        return handler != null && handler.getMRU() >= cost;
    }

    // 要先排好几笔、晚点一起扣的地方（混合端等伤害生效再扣）拿它当预算一笔笔减，结论和依次调 playerUseMRU 一样
    public static long availableFromStorages(Player player) {
        return availableFromStorages(player, false);
    }

    public static long availableFromStorages(Player player, boolean skipCurios) {
        if (player.getAbilities().instabuild) {
            return Long.MAX_VALUE;
        }
        List<IMRUHandlerItem> storages = storages(player, skipCurios);
        for (IMRUHandlerItem storage : storages) {
            if (storage.isInfinite()) {
                return Long.MAX_VALUE;
            }
        }
        return totalStored(storages) + MatrixPool.available(player);
    }

    public static boolean tryDrainFromStorages(Player player, int amount) {
        return tryDrainFromStorages(player, amount, false);
    }

    public static boolean tryDrainFromStorages(Player player, int amount, boolean skipCurios) {
        return tryDrainFromStorages(player, amount, skipCurios, false);
    }

    private static boolean tryDrainFromStorages(Player player, int amount, boolean skipCurios, boolean finiteOnly) {
        if (player.getAbilities().instabuild) {
            return true;
        }
        int need = Math.abs(amount);

        List<IMRUHandlerItem> storages = storages(player, skipCurios);
        // 带着无尽 MRU 晶体（只放创造栏，registry/ECCreative）时全由它付：它扣多少都不减，身上别的储存物品一点不动。
        // finiteOnly 时不认它，按别的储存物品和容量算
        if (storages.removeIf(IMRUHandlerItem::isInfinite) && !finiteOnly) {
            return true;
        }
        if (totalStored(storages) + MatrixPool.available(player) < need) {
            return false;
        }
        int remaining = need;
        for (IMRUHandlerItem storage : storages) {
            remaining -= storage.extractMRU(remaining, true);
            if (remaining <= 0) {
                break;
            }
        }
        // 储存物品凑不够的部分由矩阵容量付（上面已经核过合计够）
        if (remaining > 0) {
            MatrixPool.drain(player, remaining);
        }
        return true;
    }

    public static long finiteFromStorages(Player player) {
        long total = 0L;
        for (IMRUHandlerItem storage : storages(player, false)) {
            if (!storage.isInfinite()) {
                total += Math.max(0, storage.getMRU());
            }
        }
        return total + Math.max(0, MatrixPool.available(player));
    }

    public static boolean hasInfiniteStorage(Player player) {
        for (IMRUHandlerItem storage : storages(player, false)) {
            if (storage.isInfinite()) {
                return true;
            }
        }
        return false;
    }

    // 这个类里所有判断和扣费共用这一份收集顺序，护盾也走这里
    private static List<IMRUHandlerItem> storages(Player player, boolean skipCurios) {
        List<IMRUHandlerItem> storages = new ArrayList<>();
        Consumer<ItemStack> visit = stack -> collect(stack, storages);
        CuriosCompat.forEachEquipped(player, stack -> {
            if (!skipCurios || CurioSeal.isExempt(stack)) {
                visit.accept(stack);
            }
        });
        player.getInventory().armor.forEach(visit);
        player.getInventory().items.forEach(visit);
        player.getInventory().offhand.forEach(visit);
        return storages;
    }

    private static long totalStored(List<IMRUHandlerItem> storages) {
        long available = 0;
        for (IMRUHandlerItem storage : storages) {
            available += storage.getMRU();
        }
        return available;
    }

    private static void collect(ItemStack stack, List<IMRUHandlerItem> out) {
        if (stack.isEmpty()) {
            return;
        }
        stack.getCapability(ECCapabilities.MRU_ITEM).ifPresent(handler -> {
            // 被配置禁用的无尽晶体不算：否则它按 Integer.MAX_VALUE 算进总量，禁用了照样全付
            if (handler.isStorage() && !(handler.isInfinite() && CuriosCompat.isDisabled(stack))) {
                out.add(handler);
            }
        });
    }
}
