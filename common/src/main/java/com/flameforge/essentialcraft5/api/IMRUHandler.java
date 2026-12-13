package com.flameforge.essentialcraft5.api;

/**
 * MRU 存储，方块实体通过 {@link ECCapabilities#MRU} 暴露，物品见 {@link IMRUHandlerItem}。
 * 签名照原作：addMRU 返回放不下的剩余量，extractMRU 返回实际取出量，布尔参数为 false 时只模拟。
 */
public interface IMRUHandler {

    int getMaxMRU();

    int getMRU();

    /** 只用于内部直接设置，结果会被夹在 [0, 上限]。 */
    void setMRU(int amount);

    /** @return 放不下的剩余量（amount ≤ 0 时原样返回 amount，与原作一致） */
    int addMRU(int amount, boolean doAdd);

    /** @return 实际取出的量 */
    int extractMRU(int amount, boolean doExtract);

    /** 平衡值，范围 [0, 2]：1 为纯净，小于 1 偏冰冻，大于 1 偏混沌。 */
    float getBalance();

    void setBalance(float balance);
}
