package com.flameforge.essentialcraft5.gun;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IMRUHandler;
import com.flameforge.essentialcraft5.registry.ECWeaponMaker;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.IntStream;

// 两端共用：服务端的菜单按钮、客户端的预览和完成按钮都用这一份。
// 部件每一格都要放同一种已开放的材料，可选格放了不合法的东西不组装；原作只要一格认得就算，别的格不认识的东西组装时照样吃掉。
// 组装只扣实际用到的格，原作把 1~18 号格各扣 1。
// 灵魂格的 MRU 转进新枪，最多 MAX_SOUL_TRANSFER；原作连 MRU 一起吃掉，永恒物质能存 100 万。
public final class GunAssembly {

    // = 枪的容量 MRUStaffItem.MAX_MRU
    public static final int MAX_SOUL_TRANSFER = 5000;

    // 界面按声明顺序列出来
    public enum Problem {
        OUTPUT_OCCUPIED("output"),
        CORE("core"),
        SOUL("soul"),
        BASE("base"),
        HANDLE("handle"),
        DEVICE("device"),
        LENS("lens"),
        LENS_HOUSING("lens_housing"),
        // 和透镜座分开报，玩家才知道是哪一处不对
        LENS_SET("lens_set"),
        SCOPE("scope"),
        SCOPE_HOUSING("scope_housing"),
        SCOPE_SET("scope_set"),
        NO_GUN_ITEM("no_gun_item");

        private final String key;

        Problem(String key) {
            this.key = key;
        }

        public String translationKey() {
            return "gui.essentialcraft5.weapon_maker.problem." + key;
        }
    }

    public record Plan(GunType type, GunParts parts, int[] consumeSlots, int soulSlot) {
    }

    public record Check(@Nullable Plan plan, Set<Problem> problems) {
        public boolean ok() {
            return plan != null;
        }
    }

    public record Result(ItemStack gun, int[] consumeSlots) {
    }

    private GunAssembly() {
    }

    // 玩家、漏斗、菜单共用，方块实体的 slotRule 委托到这里
    public static boolean accepts(GunType type, int slot, ItemStack stack) {
        GunType.SlotRole role = type.layout().role(slot);
        if (role == null || stack.isEmpty()) {
            return false;
        }
        return switch (role) {
            case OUTPUT -> false;
            case CORE -> stack.is(ECWeaponMaker.MAGIC_CORES);
            case SOUL -> stack.is(ECWeaponMaker.GUN_SOULS);
            case LENS_OPT, LENS -> GunMaterials.lensByItem(stack).isPresent();
            case LENS_HOUSING -> GunMaterials.isGatlingLensHousing(stack);
            case SCOPE_OPT, SCOPE -> GunMaterials.scopeByItem(type, stack).isPresent();
            case SCOPE_HOUSING -> GunMaterials.isSniperScopeHousing(stack);
            case BASE, DEVICE, HANDLE -> GunMaterials.bodyByItem(stack).isPresent();
        };
    }

    public static Check check(GunType type, IItemHandler inv) {
        GunType.Layout layout = type.layout();
        if (inv.getSlots() < layout.size()) {
            // 物品栏和布局对不上（不该发生）：当成什么都没放
            return new Check(null, Collections.unmodifiableSet(EnumSet.of(Problem.CORE, Problem.SOUL)));
        }
        EnumSet<Problem> problems = EnumSet.noneOf(Problem.class);
        Set<Integer> consume = new TreeSet<>();

        if (!inv.getStackInSlot(GunType.OUTPUT_SLOT).isEmpty()) {
            problems.add(Problem.OUTPUT_OCCUPIED);
        }
        int core = first(layout, GunType.SlotRole.CORE);
        if (core < 0 || !inv.getStackInSlot(core).is(ECWeaponMaker.MAGIC_CORES)) {
            problems.add(Problem.CORE);
        } else {
            consume.add(core);
        }
        int soul = first(layout, GunType.SlotRole.SOUL);
        if (soul < 0 || !inv.getStackInSlot(soul).is(ECWeaponMaker.GUN_SOULS)) {
            problems.add(Problem.SOUL);
        } else {
            consume.add(soul);
        }

        String base = uniform(inv, layout.indicesOf(GunType.SlotRole.BASE), stack -> GunMaterials.bodyByItem(stack).map(GunMaterials.Body::id));
        String handle = uniform(inv, layout.indicesOf(GunType.SlotRole.HANDLE), stack -> GunMaterials.bodyByItem(stack).map(GunMaterials.Body::id));
        String device = uniform(inv, layout.indicesOf(GunType.SlotRole.DEVICE), stack -> GunMaterials.bodyByItem(stack).map(GunMaterials.Body::id));
        partSlots(base, layout, GunType.SlotRole.BASE, Problem.BASE, consume, problems);
        partSlots(handle, layout, GunType.SlotRole.HANDLE, Problem.HANDLE, consume, problems);
        partSlots(device, layout, GunType.SlotRole.DEVICE, Problem.DEVICE, consume, problems);

        String lens = null;
        for (int slot : layout.indicesOf(GunType.SlotRole.LENS_OPT)) {
            ItemStack stack = inv.getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            Optional<GunMaterials.Lens> found = GunMaterials.lensByItem(stack);
            if (found.isPresent()) {
                lens = found.get().id();
                consume.add(slot);
            } else {
                problems.add(Problem.LENS);
            }
        }
        if (layout.has(GunType.SlotRole.LENS_HOUSING) || layout.has(GunType.SlotRole.LENS)) {
            int[] housing = layout.indicesOf(GunType.SlotRole.LENS_HOUSING);
            int[] lenses = layout.indicesOf(GunType.SlotRole.LENS);
            boolean housingOk = Arrays.stream(housing).allMatch(slot -> GunMaterials.isGatlingLensHousing(inv.getStackInSlot(slot)));
            String id = uniform(inv, lenses, stack -> GunMaterials.lensByItem(stack).map(GunMaterials.Lens::id));
            if (housingOk && id != null) {
                lens = id;
                Arrays.stream(housing).forEach(consume::add);
                Arrays.stream(lenses).forEach(consume::add);
            }
            if (!housingOk) {
                problems.add(Problem.LENS_HOUSING);
            }
            if (id == null) {
                problems.add(Problem.LENS_SET);
            }
        }

        String scope = null;
        for (int slot : layout.indicesOf(GunType.SlotRole.SCOPE_OPT)) {
            ItemStack stack = inv.getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            Optional<GunMaterials.Scope> found = GunMaterials.scopeByItem(type, stack);
            if (found.isPresent()) {
                scope = found.get().id();
                consume.add(slot);
            } else {
                problems.add(Problem.SCOPE);
            }
        }
        if (layout.has(GunType.SlotRole.SCOPE_HOUSING) || layout.has(GunType.SlotRole.SCOPE)) {
            int[] housing = layout.indicesOf(GunType.SlotRole.SCOPE_HOUSING);
            int[] scopes = layout.indicesOf(GunType.SlotRole.SCOPE);
            boolean housingOk = Arrays.stream(housing).allMatch(slot -> GunMaterials.isSniperScopeHousing(inv.getStackInSlot(slot)));
            String id = uniform(inv, scopes, stack -> GunMaterials.scopeByItem(type, stack).map(GunMaterials.Scope::id));
            if (housingOk && id != null) {
                scope = id;
                Arrays.stream(housing).forEach(consume::add);
                Arrays.stream(scopes).forEach(consume::add);
            }
            if (!housingOk) {
                problems.add(Problem.SCOPE_HOUSING);
            }
            if (id == null) {
                problems.add(Problem.SCOPE_SET);
            }
        }

        if (!problems.isEmpty() || base == null || handle == null || device == null) {
            return new Check(null, Collections.unmodifiableSet(problems));
        }
        int[] slots = consume.stream().mapToInt(Integer::intValue).toArray();
        return new Check(new Plan(type, new GunParts(base, handle, device, lens, scope), slots, soul), Collections.unmodifiableSet(problems));
    }

    public static Set<Problem> problems(GunType type, IItemHandler inv) {
        Check check = check(type, inv);
        if (gunItem(type) != null) {
            return check.problems();
        }
        EnumSet<Problem> all = check.problems().isEmpty() ? EnumSet.noneOf(Problem.class) : EnumSet.copyOf(check.problems());
        all.add(Problem.NO_GUN_ITEM);
        return Collections.unmodifiableSet(all);
    }

    // 不改物品栏：客户端也拿来画预览
    public static Optional<Result> assemble(GunType type, IItemHandler inv) {
        Check check = check(type, inv);
        Item item = gunItem(type);
        if (check.plan() == null || item == null) {
            return Optional.empty();
        }
        Plan plan = check.plan();
        ItemStack gun = new ItemStack(item);
        plan.parts().writeTo(gun);
        int transfer = Math.min(soulMRU(inv.getStackInSlot(plan.soulSlot())), MAX_SOUL_TRANSFER);
        if (transfer > 0) {
            gun.getCapability(ECCapabilities.MRU_ITEM).ifPresent(handler -> handler.setMRU(Math.min(transfer, handler.getMaxMRU())));
        }
        return Optional.of(new Result(gun, plan.consumeSlots()));
    }

    public static ItemStack preview(GunType type, IItemHandler inv) {
        Optional<Result> result = assemble(type, inv);
        if (result.isPresent()) {
            return result.get().gun();
        }
        Item item = gunItem(type);
        Check check = check(type, inv);
        if (item != null && !check.problems().contains(Problem.CORE) && !check.problems().contains(Problem.SOUL)) {
            return new ItemStack(item);
        }
        return ItemStack.EMPTY;
    }

    @Nullable
    public static Item gunItem(GunType type) {
        return ForgeRegistries.ITEMS.containsKey(type.itemId()) ? ForgeRegistries.ITEMS.getValue(type.itemId()) : null;
    }

    public static int soulMRU(ItemStack soul) {
        return soul.isEmpty() ? 0 : soul.getCapability(ECCapabilities.MRU_ITEM).map(IMRUHandler::getMRU).orElse(0);
    }

    private static int first(GunType.Layout layout, GunType.SlotRole role) {
        int[] slots = layout.indicesOf(role);
        return slots.length == 0 ? -1 : slots[0];
    }

    @Nullable
    private static String uniform(IItemHandler inv, int[] slots, Function<ItemStack, Optional<String>> idOf) {
        if (slots.length == 0) {
            return null;
        }
        String id = null;
        for (int slot : slots) {
            Optional<String> found = idOf.apply(inv.getStackInSlot(slot));
            if (found.isEmpty() || id != null && !id.equals(found.get())) {
                return null;
            }
            id = found.get();
        }
        return id;
    }

    private static void partSlots(@Nullable String id, GunType.Layout layout, GunType.SlotRole role, Problem problem,
                                  Set<Integer> consume, Set<Problem> problems) {
        if (id == null) {
            problems.add(problem);
        } else {
            IntStream.of(layout.indicesOf(role)).forEach(consume::add);
        }
    }
}
