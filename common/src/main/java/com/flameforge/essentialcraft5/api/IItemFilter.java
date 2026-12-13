package com.flameforge.essentialcraft5.api;

/**
 * 物品过滤器，由过滤器物品的 Item 类实现；别的模块只认这个接口和标签 {@code essentialcraft5:filters}，判定走 {@link ItemFilters}。
 * 两个方法对同一个物品必须恒定，不看 NBT。
 */
public interface IItemFilter {

    /** 黑名单：样本里任一匹配就拒，否则收（空黑名单什么都收）。false = 白名单：任一匹配才收（空白名单什么都不收） */
    boolean isBlacklist();

    /** 高级过滤器才读 {@link ItemFilters.Flag} 的开关（忽略耐久、忽略 NBT、按标签） */
    boolean isAdvanced();
}
