package com.flameforge.essentialcraft5.api;

/** ESPE（末影之星脉冲能量）存储，通过 {@link ECCapabilities#ESPE} 暴露；米斯莱水晶产出，熔炉、五芒星、风之符文消耗。 */
public interface IESPEHandler {

    double getMaxESPE();

    double getESPE();

    void setESPE(double amount);

    /** @return 放不下的剩余量 */
    double addESPE(double amount, boolean doAdd);

    /** @return 实际取出的量 */
    double extractESPE(double amount, boolean doExtract);

    int getTier();
}
