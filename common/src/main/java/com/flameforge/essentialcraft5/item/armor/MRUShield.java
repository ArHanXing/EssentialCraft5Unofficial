package com.flameforge.essentialcraft5.item.armor;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.gun.RayHitGate;
import com.flameforge.essentialcraft5.item.MRUStaffItem;
import com.flameforge.essentialcraft5.item.PerThreadList;
import com.flameforge.essentialcraft5.item.attunement.AttunementGains;
import com.flameforge.essentialcraft5.item.bauble.BaubleEffects;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.registry.ECBaubles;
import com.flameforge.essentialcraft5.registry.ECTags;
import com.flameforge.essentialcraft5.util.ECShieldBlocks;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// LOW、不收已取消：η、σ、ζ、ι 这些 NORMAL 饰品先改伤害，花费按改过的算（原作 ISpecialArmor 在整个 LivingHurtEvent 之后才算）；虚空胸甲闪避在 HIGH，闪掉的收不到。
// 每件份额都按进来的伤害算，扣不起这件就不挡；η 翻倍多出的一半不让护盾吸收；新覆盖面只盖有攻击者、不是自己也不是玩家的，扣电不认无尽晶体（它在生存里流通，靠它付就全免了）。
// 混合端插件事件夹在 LivingHurtEvent 和 LivingDamageEvent 之间，领地拦下的攻击先扣电就白掉电：混合端只算、记待付，到 LivingDamageEvent 再扣；纯 Forge 当场扣。
// defer 的 onPaid 按登记先后执行，宅男反伤（NORMAL 登记）先于扣电；整下吃掉时没有 LivingDamageEvent，同调点、矩阵分流损伤靠这里补记；本类取消后，同级以下不收已取消的收不到。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class MRUShield {

    /** 四件的份额加起来是这么多（原作 damageReduceAmount / 20） */
    public static final int TOTAL_SHARES = 20;
    /** 挡伤害时四件的顺序（头 / 胸 / 腿 / 靴）：身上储存物品不够付全部时，排前面的先付 */
    private static final ArmorItem.Type[] ORDER = {ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS};
    /** 混合端等 LivingDamageEvent 的记录超过这么多条就先丢最早的（正常只有 0~2 条） */
    private static final int MAX_PENDING = 32;

    public record Charge(ArmorItem.Type type, int cost, boolean finiteOnly) {

        public Charge(ArmorItem.Type type, int cost) {
            this(type, cost, false);
        }
    }

    public record Outcome(float remaining, float absorbed) {
    }

    private record Pending(Player player, DamageSource source, long tick, List<Charge> charges, @Nullable Runnable onPaid) {
    }

    private record Whole(Player player, DamageSource source, long tick) {
    }

    // 记账和扣费在同一下伤害里，按线程各存各的
    private static final PerThreadList<Pending> PENDING = new PerThreadList<>();
    private static final PerThreadList<Whole> WHOLE = new PerThreadList<>();

    private MRUShield() {
    }

    // 原作 1.12 的 ISpecialArmor 按 (int) max(1, 吸收量) 调 damageArmor，所以每件至少按 1 点算。
    // 极大的伤害夹到 int 上限：扣不起就不挡，带着无尽 MRU 晶体时照付。
    public static int cost(float damage, int share, int perPoint) {
        return cost(damage, share, perPoint, 1D);
    }

    public static int cost(float damage, double share, int perPoint, double priceMultiplier) {
        double points = Math.max(1D, Math.floor((double) damage * share / TOTAL_SHARES));
        double price = Math.max(0L, Math.round(perPoint * priceMultiplier));
        return (int) Math.max(0D, Math.min(Integer.MAX_VALUE, points * price));
    }

    @Nullable
    public static ItemStack wornPiece(LivingEntity entity, ArmorItem.Type type) {
        ItemStack stack = entity.getItemBySlot(type.getSlot());
        return stack.getItem() instanceof IMRUShieldArmor && stack.getItem() instanceof ArmorItem armor && armor.getType() == type ? stack : null;
    }

    public static boolean excluded(DamageSource source) {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(ECTags.UNSHIELDABLE);
    }

    @Nullable
    public static IMRUShieldArmor.Coverage coverageFor(Player player, ItemStack stack, DamageSource source) {
        if (!(stack.getItem() instanceof IMRUShieldArmor armor) || excluded(source)) {
            return null;
        }
        IMRUShieldArmor.Coverage coverage = armor.coverage(stack, source);
        if (coverage == null || !(coverage.share() > 0D)) {
            return null;
        }
        if (coverage.extended()) {
            Entity attacker = source.getEntity();
            if (attacker == null || attacker == player || attacker instanceof Player) {
                return null;
            }
        }
        return coverage;
    }

    // 条件和 BaubleCombatEvents.onBaubleLivingHurt 里「受到」那一支一致，两处要一起改。
    // η 之后别的 NORMAL 监听器按比例改伤害（矩阵分流、相性减伤）时，多出来的仍是一半。
    public static float etaExtra(Player player, float amount) {
        if (BaubleEffects.isBaubleDamage() || !BaubleEffects.has(player, ECBaubles.ETA_AMULET.get())) {
            return 0F;
        }
        return amount / 2F;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onMRUShieldAbsorb(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide) {
            return;
        }
        float amount = event.getAmount();
        if (!(amount > 0F) || !Float.isFinite(amount)) {
            return;
        }
        DamageSource source = event.getSource();
        if (excluded(source)) {
            return;
        }
        float exempt = etaExtra(player, amount);
        float shieldable = amount - exempt;
        boolean hybrid = RayHitGate.isBukkitHybrid();
        List<Charge> charges = hybrid ? new ArrayList<>(ORDER.length) : null;
        Outcome outcome = settle(player, source, shieldable, charges);
        if (!(outcome.absorbed() > 0F)) {
            return;
        }
        float remaining = exempt + outcome.remaining();
        float absorbed = outcome.absorbed();
        if (hybrid) {
            defer(player, source, charges, () -> afterAbsorbed(player, source, amount, absorbed, remaining));
        }
        if (remaining <= 0F) {
            markWhole(player, source);
            event.setCanceled(true);
        } else {
            event.setAmount(remaining);
        }
        if (!hybrid) {
            afterAbsorbed(player, source, amount, absorbed, remaining);
        }
    }

    private static void afterAbsorbed(Player player, DamageSource source, float incoming, float absorbed, float remaining) {
        if (remaining <= 0F) {
            AttunementGains.armorHitAbsorbed(player, source);
        }
        MinecraftForge.EVENT_BUS.post(new MRUShieldAbsorbedEvent(player, source, incoming, absorbed, remaining));
    }

    // damage 整个当可挡的，η 那一半在 onMRUShieldAbsorb 里先扣掉
    public static float absorb(Player player, DamageSource source, float damage) {
        return settle(player, source, damage, null).remaining();
    }

    // 储存物品、矩阵容量的合计当预算一笔笔减，结论和依次调 pay 一样，不会几件重复算同一份储存物品
    public static float plan(Player player, DamageSource source, float damage, List<Charge> out) {
        return settle(player, source, damage, out).remaining();
    }

    public static Outcome settle(Player player, DamageSource source, float damage, @Nullable List<Charge> out) {
        if (excluded(source) || !(damage > 0F)) {
            return new Outcome(Math.max(0F, damage), 0F);
        }
        Budget budget = out != null ? Budget.of(player) : null;
        double blocked = 0D;
        for (ArmorItem.Type type : ORDER) {
            ItemStack stack = wornPiece(player, type);
            // 原作 getProperties：这件自己没电时吸收比例是 0，不会去扣身上的储存物品
            if (stack == null) {
                continue;
            }
            int own = MRUStaffItem.storedMRU(stack);
            if (own <= 0) {
                continue;
            }
            IMRUShieldArmor.Coverage coverage = coverageFor(player, stack, source);
            if (coverage == null) {
                continue;
            }
            IMRUShieldArmor armor = (IMRUShieldArmor) stack.getItem();
            int cost = cost(damage, coverage.share(), armor.mruPerDamage(stack), coverage.priceMultiplier());
            boolean finiteOnly = coverage.extended();
            if (budget == null) {
                if (pay(player, stack, cost, finiteOnly)) {
                    blocked += coverage.share();
                }
            } else if (budget.take(cost, finiteOnly, own)) {
                out.add(new Charge(type, cost, finiteOnly));
                blocked += coverage.share();
            }
        }
        float remaining = remainingAfter(damage, blocked);
        return new Outcome(remaining, damage - remaining);
    }

    private static float remainingAfter(float damage, double blocked) {
        if (blocked >= TOTAL_SHARES) {
            return 0F;
        }
        return (float) (damage * (TOTAL_SHARES - blocked) / TOTAL_SHARES);
    }

    // 扣费顺序和别的花费共用 MRUDrain.payShield；不打魔力相性的折扣，护盾价钱另有同调阶的降价
    public static boolean pay(Player player, ItemStack own, int cost, boolean finiteOnly) {
        return MRUDrain.payShield(player, own, cost, finiteOnly);
    }

    private static final class Budget {
        private final boolean unlimited;
        private final boolean infinite;
        private long finite;

        private Budget(boolean unlimited, boolean infinite, long finite) {
            this.unlimited = unlimited;
            this.infinite = infinite;
            this.finite = finite;
        }

        static Budget of(Player player) {
            if (player.getAbilities().instabuild) {
                return new Budget(true, true, Long.MAX_VALUE);
            }
            return new Budget(false, MRUDrain.hasInfiniteStorage(player), MRUDrain.finiteFromStorages(player));
        }

        // 结论要和依次调 pay 一样
        boolean take(int cost, boolean finiteOnly, int own) {
            if (cost <= 0 || unlimited || (infinite && !finiteOnly)) {
                return true;
            }
            if (finite >= cost) {
                finite -= cost;
                return true;
            }
            return own >= cost;
        }
    }

    private static void markWhole(Player player, DamageSource source) {
        long now = player.level().getGameTime();
        List<Whole> wholes = WHOLE.mine();
        if (!wholes.isEmpty()) {
            wholes.removeIf(whole -> whole.tick() != now);
            if (wholes.size() >= MAX_PENDING) {
                wholes.remove(0);
            }
        }
        wholes.add(new Whole(player, source, now));
    }

    // 纯 Forge 上这时已经扣过电；混合端上只是算好了，等 LivingDamageEvent 到了才扣
    public static boolean tookWholeHit(Player player, DamageSource source) {
        List<Whole> wholes = WHOLE.mine();
        if (wholes.isEmpty()) {
            return false;
        }
        long now = player.level().getGameTime();
        for (Whole whole : wholes) {
            if (whole.player() == player && whole.source() == source && whole.tick() == now) {
                return true;
            }
        }
        return false;
    }

    // charges 可以是空表，只挂 onPaid；插件拦下的到不了 LivingDamageEvent，下一次记账时清掉
    public static void defer(Player player, DamageSource source, List<Charge> charges, @Nullable Runnable onPaid) {
        long now = player.level().getGameTime();
        List<Pending> pendings = PENDING.mine();
        if (!pendings.isEmpty()) {
            // 不是这一刻的都是被插件拦下、走不到 LivingDamageEvent 的，丢掉不扣
            pendings.removeIf(pending -> pending.tick() != now);
            if (pendings.size() >= MAX_PENDING) {
                pendings.remove(0);
            }
        }
        pendings.add(new Pending(player, source, now, List.copyOf(charges), onPaid));
    }

    /**
     * 混合端：这一下的伤害生效了（插件放行），按 LivingHurtEvent 时算好的扣，再做挂上的副作用。
     * 被盾牌整下挡掉的（{@link ECShieldBlocks#fullyShielded}）只删记录、不扣不做：混合端在 LivingHurtEvent 之后才算举盾，挡满照样发
     * {@code LivingDamageEvent(0)}；纯 Forge 举盾在 LivingHurtEvent 之前就把伤害扣成 0，盔甲不挡不扣、宅男反伤不反，两边对齐。
     * <p>
     * 不看这一下的 LivingHurtEvent 有没有被取消（和 ζ / ι / ξ 不同）：挡满时取消它的就是 {@link #onMRUShieldAbsorb} 自己，看了就成了挡满白挡、
     * 不扣电，宅男反伤也会在挡满时不反；而纯 Forge 在 LOW / NORMAL 里当场扣电、当场反伤，排在后面的模组再取消也已经扣了、反了，混合端现在和它一致。
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onMRUShieldPayDeferred(LivingDamageEvent event) {
        List<Pending> pendings = PENDING.mine();
        if (pendings.isEmpty() || !(event.getEntity() instanceof Player player) || player.level().isClientSide) {
            return;
        }
        DamageSource source = event.getSource();
        boolean shielded = ECShieldBlocks.fullyShielded(player, source, event.getAmount());
        long now = player.level().getGameTime();
        List<Pending> matched = null;
        for (int i = 0; i < pendings.size(); i++) {
            Pending pending = pendings.get(i);
            if (pending.player() == player && pending.source() == source) {
                if (matched == null) {
                    matched = new ArrayList<>(2);
                }
                matched.add(pending);
                pendings.remove(i--);
            }
        }
        if (matched == null) {
            return;
        }
        for (Pending pending : matched) {
            if (pending.tick() != now || shielded) {
                continue;
            }
            for (Charge charge : pending.charges()) {
                ItemStack stack = wornPiece(player, charge.type());
                if (stack != null) {
                    pay(player, stack, charge.cost(), charge.finiteOnly());
                }
            }
            if (pending.onPaid() != null) {
                pending.onPaid().run();
            }
        }
    }

    public static List<Charge> pendingCharges(Player player, DamageSource source) {
        List<Charge> out = new ArrayList<>();
        for (Pending pending : PENDING.mine()) {
            if (pending.player() == player && pending.source() == source) {
                out.addAll(pending.charges());
            }
        }
        return out;
    }

    public static boolean hasPending(Player player, DamageSource source) {
        for (Pending pending : PENDING.mine()) {
            if (pending.player() == player && pending.source() == source) {
                return true;
            }
        }
        return false;
    }

    // 两张表只在同一刻里有用，每刻清掉：只等下一次登记时清的话，没人再挨打就一直挂着玩家对象，下线了也回收不掉
    @SubscribeEvent
    public static void onMRUShieldServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            if (!PENDING.isEmpty()) {
                PENDING.clear();
            }
            if (!WHOLE.isEmpty()) {
                WHOLE.clear();
            }
        }
    }

    @SubscribeEvent
    public static void onMRUShieldServerStopping(ServerStoppingEvent event) {
        PENDING.clear();
        WHOLE.clear();
    }
}
