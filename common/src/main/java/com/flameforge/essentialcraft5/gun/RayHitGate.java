package com.flameforge.essentialcraft5.gun;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

// 打中就加矩阵损伤，不看伤害生效没有；攻击本身被拦下（PvP、队伍、出生无敌、领地、混合端插件）才不算。不另发事件：再发一次 LivingAttackEvent 别的模组的命中效果会触发两遍。
// 混合端把插件的伤害事件发在 LivingHurtEvent 和 LivingDamageEvent 之间：到了前者没到后者，混合端上是插件拦了，纯 Forge 上只是伤害没生效。
// 没到 LivingHurtEvent 的（无敌帧）在混合端按同一射手最近 RECENT_ALLOWED_TICKS 刻内被放行过算：插件拦下时不设无敌帧。观察记录按线程存，begin / end 成对、可嵌套。
// landed、probePassed 给轨道打击、二分场用，口径和 allowed 不同。纯 Forge 里玩家挨 0 伤害到不了 LivingHurtEvent，混合端会一路发到插件那里，不要拿 0 伤害探测玩家。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class RayHitGate {

    /** 混合端上「最近被放行过」的有效期（刻）：覆盖无敌帧（原版 20 刻、超过一半才挡） */
    public static final int RECENT_ALLOWED_TICKS = 20;
    private static final int PRUNE_THRESHOLD = 256;

    public static final class Watch {
        final DamageSource source;
        final LivingEntity target;
        @Nullable
        final Watch outer;
        @Nullable
        LivingAttackEvent attack;
        @Nullable
        LivingHurtEvent hurt;
        @Nullable
        LivingDamageEvent damage;
        boolean damageReached;
        boolean hurtResult;

        Watch(DamageSource source, LivingEntity target, @Nullable Watch outer) {
            this.source = source;
            this.target = target;
            this.outer = outer;
        }

        public boolean hurtResult() {
            return hurtResult;
        }

        // 只在 hurt 返回以后看才有意义
        public boolean landed() {
            return attackAllowed() && damage != null && !damage.isCanceled();
        }

        // 纯 Forge 里对玩家永远是 false，Player.hurt 对 0 伤害直接返回；混合端不滤 0 伤害，放行时为真
        public boolean probePassed() {
            if (!attackAllowed() || hurt == null || hurt.isCanceled()) {
                return false;
            }
            return !isBukkitHybrid() || (damage != null && !damage.isCanceled());
        }

        public boolean attackAllowed() {
            return attack != null && !attack.isCanceled();
        }

        public boolean hurtReached() {
            return hurt != null;
        }

        /** LivingHurtEvent 最终被取消或伤害被改成 ≤ 0（纯 Forge 这时不会再发 LivingDamageEvent） */
        public boolean hurtZeroed() {
            return hurt != null && (hurt.isCanceled() || hurt.getAmount() <= 0F);
        }

        public boolean damageReached() {
            return damageReached;
        }

        // LivingDamageEvent 跑完所有监听器以后的值，已过护甲、附魔、伤害吸收；只在 hurt 返回以后看
        public float dealt() {
            return damage == null || damage.isCanceled() ? 0F : Math.max(0F, damage.getAmount());
        }
    }

    // 纯 Forge 在这两种情况下都不再发 LivingDamageEvent；混合端对 0 伤害照发插件事件，放行后照发 LivingDamageEvent(0)。
    // 在 LivingDamageEvent 里认打实的地方拿事先记下的 LivingHurtEvent 问它，两种环境的结论才一样。
    public static boolean hurtZeroed(LivingHurtEvent event) {
        return event.isCanceled() || !(event.getAmount() > 0F);
    }

    private record Pair(UUID target, UUID shooter) {
    }

    // 按线程存：几个维度同时结算时各看各的
    private static final ThreadLocal<Watch> CURRENT = new ThreadLocal<>();
    private static final Map<Pair, Integer> RECENT = new HashMap<>();
    @Nullable
    private static Boolean hybrid;
    @Nullable
    private static Boolean hybridOverride;

    private RayHitGate() {
    }

    // 和 end 成对，在同一条线程上，放在 try / finally 里
    public static Watch begin(DamageSource source, LivingEntity target) {
        Watch watch = new Watch(source, target, CURRENT.get());
        CURRENT.set(watch);
        return watch;
    }

    public static void end(Watch watch) {
        if (watch.outer == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(watch.outer);
        }
    }

    // source 每次新建一个实例，监听器按实例身份认这一发
    public static Watch observe(LivingEntity target, DamageSource source, float amount) {
        return observe(target, source, amount, null);
    }

    // 要在 hurt 中途看这一下落没落下的调用方用，比如 Zombie.hurt 在 super.hurt 返回后发的叫增援事件；
    // LivingDamageEvent 发过以后 landed() 就是定论
    public static Watch observe(LivingEntity target, DamageSource source, float amount, @Nullable Consumer<Watch> started) {
        Watch watch = begin(source, target);
        try {
            if (started != null) {
                started.accept(watch);
            }
            watch.hurtResult = target.hurt(source, amount);
        } finally {
            end(watch);
        }
        return watch;
    }

    public static boolean allowed(Watch watch, LivingEntity shooter, int tick) {
        boolean bukkit = isBukkitHybrid();
        Pair pair = new Pair(watch.target.getUUID(), shooter.getUUID());
        boolean recent = bukkit && !watch.hurtReached() && recentlyAllowed(RECENT.get(pair), tick);
        boolean ok = verdict(watch.attackAllowed(), watch.hurtReached(), watch.hurtZeroed(), watch.damageReached(), bukkit, recent);
        if (ok && bukkit && watch.hurtReached()) {
            if (RECENT.size() >= PRUNE_THRESHOLD) {
                RECENT.values().removeIf(at -> !recentlyAllowed(at, tick));
            }
            RECENT.put(pair, tick);
        }
        return ok;
    }

    // 纯函数，GameTest 直接测混合端的几种情况
    public static boolean verdict(boolean attackAllowed, boolean hurtReached, boolean hurtZeroed, boolean damageReached,
                                  boolean bukkitHybrid, boolean recentlyAllowed) {
        if (!attackAllowed) {
            return false;
        }
        if (hurtReached) {
            if (damageReached) {
                return true;
            }
            // 到了 LivingHurtEvent、没到 LivingDamageEvent：混合端 = 插件拦了；纯 Forge 只有「伤害没生效」才会这样
            return !bukkitHybrid && hurtZeroed;
        }
        return !bukkitHybrid || recentlyAllowed;
    }

    // 服务器重启后刻数从 0 算起，比现在还晚的当过期
    static boolean recentlyAllowed(@Nullable Integer at, int tick) {
        if (at == null) {
            return false;
        }
        int age = tick - at;
        return age >= 0 && age <= RECENT_ALLOWED_TICKS;
    }

    // 混合端：服务端类加载器里找得到 org.bukkit 的主类；结果缓存
    public static boolean isBukkitHybrid() {
        if (hybridOverride != null) {
            return hybridOverride;
        }
        Boolean known = hybrid;
        if (known == null) {
            known = detectBukkit();
            hybrid = known;
        }
        return known;
    }

    // 三个加载器哪个找得到都算：混合端把插件接口和打过补丁的原版类放在服务端核心的加载器里
    private static boolean detectBukkit() {
        for (ClassLoader loader : new ClassLoader[]{MinecraftServer.class.getClassLoader(), Thread.currentThread().getContextClassLoader(),
                RayHitGate.class.getClassLoader()}) {
            if (loader == null) {
                continue;
            }
            try {
                Class.forName("org.bukkit.Bukkit", false, loader);
                return true;
            } catch (ClassNotFoundException | LinkageError e) {
                // 这个加载器看不到，试下一个
            }
        }
        return false;
    }

    // 全局的，只在同一段同步代码里设、测、置回 null
    public static void setHybridForTest(@Nullable Boolean value) {
        hybridOverride = value;
    }

    @Nullable
    private static Watch find(DamageSource source, LivingEntity entity) {
        if (entity.level().isClientSide()) {
            return null;
        }
        for (Watch watch = CURRENT.get(); watch != null; watch = watch.outer) {
            if (watch.source == source && watch.target == entity) {
                return watch;
            }
        }
        return null;
    }

    // LOWEST、不收已取消的：记下事件对象，hurt 返回后再看它最终是否被取消
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onGunRayAttackReached(LivingAttackEvent event) {
        if (CURRENT.get() == null) {
            return;
        }
        Watch watch = find(event.getSource(), event.getEntity());
        if (watch != null && watch.attack == null) {
            watch.attack = event;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onGunRayHurtReached(LivingHurtEvent event) {
        if (CURRENT.get() == null) {
            return;
        }
        Watch watch = find(event.getSource(), event.getEntity());
        if (watch != null && watch.hurt == null) {
            watch.hurt = event;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onGunRayDamageReached(LivingDamageEvent event) {
        if (CURRENT.get() == null) {
            return;
        }
        Watch watch = find(event.getSource(), event.getEntity());
        if (watch != null) {
            watch.damageReached = true;
            if (watch.damage == null) {
                watch.damage = event;
            }
        }
    }

    @SubscribeEvent
    public static void onGunRayServerStopping(ServerStoppingEvent event) {
        RECENT.clear();
        CURRENT.remove();
    }
}
