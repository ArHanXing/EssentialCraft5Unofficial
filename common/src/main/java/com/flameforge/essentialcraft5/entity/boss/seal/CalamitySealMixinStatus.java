package com.flameforge.essentialcraft5.entity.boss.seal;

// 混入插件在准备阶段就会加载它，不能引用游戏类
public final class CalamitySealMixinStatus {

    /** EnchantmentHelper 要改到的方法数：getTagEnchantmentLevel、getEnchantmentsForCrafting、setEnchantments */
    public static final int HELPER_EXPECTED = 3;
    /** ItemStack 要补上的方法数：getEnchantmentLevel、getAllEnchantments */
    public static final int STACK_EXPECTED = 2;

    static volatile boolean configLoaded;
    static volatile int helperMethods;
    static volatile int stackMethods;

    private CalamitySealMixinStatus() {
    }

    public static boolean complete() {
        return configLoaded && helperMethods >= HELPER_EXPECTED && stackMethods >= STACK_EXPECTED;
    }

    public static String describe() {
        return "config=" + configLoaded + " helper=" + helperMethods + "/" + HELPER_EXPECTED + " stack=" + stackMethods + "/" + STACK_EXPECTED;
    }
}
