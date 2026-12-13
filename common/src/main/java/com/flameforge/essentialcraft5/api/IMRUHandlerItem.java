package com.flameforge.essentialcraft5.api;

/**
 * 物品上的 MRU 存储，通过 {@link ECCapabilities#MRU_ITEM} 暴露。
 * isStorage 为 true 的物品当玩家的 MRU 电池，用耗 MRU 的物品时先从它们扣（{@code mru.MRUDrain}）。
 */
public interface IMRUHandlerItem extends IMRUHandler {

    boolean isStorage();

    void setStorage(boolean storage);

    /** 无底的储存物品：扣多少都不减，MRUDrain 见到它就由它全付。 */
    default boolean isInfinite() {
        return false;
    }
}
