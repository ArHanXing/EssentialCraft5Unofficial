package com.flameforge.essentialcraft5.config;

import com.flameforge.essentialcraft5.util.ECDamageKinds;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.ModConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

// 每台机器在自己的方块实体里写静态嵌套类 Config 和 define(Builder)，所在模块注册类的 init() 里调 ECConfig.machine 登记。
// 规格在 register 时一次建好，所以登记必须在主类构造器调 register 之前。
// 玩法数值放 SERVER（NeoForge 自动同步给客户端）；纯客户端的显示开关放 CLIENT，每台电脑一份，服务器不管也不同步。
// 不要在注册阶段、方块实体构造器里读配置，SERVER 配置进世界才加载；读值一律用 get，开发环境里直接 get() 会抛异常。
public final class ECConfig {

    /** 原作 ApiCore.GENERATOR_MAX_MRU_GENERIC */
    public static final int GENERATOR_MAX_MRU = 10000;
    /** 原作 ApiCore.DEVICE_MAX_MRU_GENERIC */
    public static final int DEVICE_MAX_MRU = 5000;

    private static final List<Consumer<ModConfigSpec.Builder>> GENERAL = new ArrayList<>();
    private static final List<Consumer<ModConfigSpec.Builder>> MACHINES = new ArrayList<>();
    private static final List<Consumer<ModConfigSpec.Builder>> CLIENT = new ArrayList<>();
    private static ModConfigSpec serverSpec;
    private static ModConfig serverConfig;
    /** 没有任何模块登记 CLIENT 小节时为 null（不生成空的 essentialcraft5-client.toml） */
    private static ModConfigSpec clientSpec;

    private ECConfig() {
    }

    public static void machine(Consumer<ModConfigSpec.Builder> section) {
        if (serverSpec != null) {
            throw new IllegalStateException("配置规格已经建好了，机器配置要在模块 init() 里登记");
        }
        MACHINES.add(section);
    }

    // 一组相关的项想放进自己的子小节，就在 define 里自己 push / pop
    public static void general(Consumer<ModConfigSpec.Builder> section) {
        if (serverSpec != null) {
            throw new IllegalStateException("配置规格已经建好了，通用配置要在模块 init() 里登记");
        }
        GENERAL.add(section);
    }

    // 专用服上 CLIENT 配置永远不加载。渲染代码每帧读的，在 ModConfigEvent 里判 isClientConfig 后缓存到静态字段：
    // 每帧读 ConfigValue 会装箱、还要查一次 map。其余地方用 getClient。
    public static void client(Consumer<ModConfigSpec.Builder> section) {
        if (serverSpec != null) {
            throw new IllegalStateException("配置规格已经建好了，客户端配置要在模块 init() 里登记");
        }
        CLIENT.add(section);
    }

    public static void register(ModContainer container) {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("General settings.", "通用设置").push("general");
        GENERAL.forEach(section -> section.accept(builder));
        // 框架自己的小节不属于哪个模块、没有模块 init 可以登记，直接写在这里：权限检查 general.protection（ECProtection）、
        // 伤害分类 general.damage_kinds（ECDamageKinds）
        ECProtection.Config.define(builder);
        ECDamageKinds.Config.define(builder);
        builder.pop();
        builder.comment("Machine values, ported from EssentialCraft 4 Unofficial's tileentities.* config.",
                "机器数值，对应原作 tileentities.* 配置").push("machines");
        MACHINES.forEach(section -> section.accept(builder));
        builder.pop();
        serverSpec = builder.build();
        // 和 container.registerConfig 一样，只是要留下 ModConfig：客户端收到重发的配置时按它载入（ConfigTracker 的文件表不再公开）
        serverConfig = ConfigTracker.INSTANCE.registerConfig(ModConfig.Type.SERVER, serverSpec, container);
        if (!CLIENT.isEmpty()) {
            ModConfigSpec.Builder client = new ModConfigSpec.Builder();
            CLIENT.forEach(section -> section.accept(client));
            clientSpec = client.build();
            container.registerConfig(ModConfig.Type.CLIENT, clientSpec);
        }
    }

    public static ModConfig serverConfig() {
        return serverConfig;
    }

    public static ModConfigSpec clientSpec() {
        return clientSpec;
    }

    public static boolean isClientConfig(ModConfig config) {
        return clientSpec != null && config.getSpec() == clientSpec;
    }

    public static <T> T getClient(ModConfigSpec.ConfigValue<T> value) {
        return clientSpec != null && clientSpec.isLoaded() ? value.get() : value.getDefault();
    }

    public static ModConfigSpec spec() {
        return serverSpec;
    }

    private static boolean loaded() {
        return serverSpec != null && serverSpec.isLoaded();
    }

    public static int get(ModConfigSpec.IntValue value) {
        return loaded() ? value.get() : value.getDefault();
    }

    public static double get(ModConfigSpec.DoubleValue value) {
        return loaded() ? value.get() : value.getDefault();
    }

    public static boolean get(ModConfigSpec.BooleanValue value) {
        return loaded() ? value.get() : value.getDefault();
    }

    public static <T> T getValue(ModConfigSpec.ConfigValue<T> value) {
        return loaded() ? value.get() : value.getDefault();
    }
}
