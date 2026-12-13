package com.flameforge.essentialcraft5.enrichment;

import com.flameforge.essentialcraft5.api.IMRUHandler;
import com.flameforge.essentialcraft5.blockentity.EnrichmentControllerBlockEntity;
import com.flameforge.essentialcraft5.mru.MRUBalance;

// getBalance 报控制器的真实平衡值：原作三个包装类都少写了 return，恒报 1.0，富集仓成了「洗平衡值」的机器。
// 部件没连着已成形的控制器时存量、上限都是 0；原作部件引用的控制器拆了也照样能抽。
// 接收器对外存量恒为 0：它本来就取不出，宝石误绑到接收器上时显示「目标没有 MRU」，而不是「工作中」却一点也拉不到。
// setMRU 不透传，外面的东西不该绕过存储规则；setBalance 透传（同原作），平衡值没有容量规则可绕
public final class ControllerMRUView implements IMRUHandler {

    public enum Mode {
        INPUT,
        OUTPUT
    }

    private final EnrichmentLink link;
    private final Mode mode;

    public ControllerMRUView(EnrichmentLink link, Mode mode) {
        this.link = link;
        this.mode = mode;
    }

    @Override
    public int getMaxMRU() {
        EnrichmentControllerBlockEntity c = link.controller();
        return c == null ? 0 : c.storage().getMaxMRU();
    }

    @Override
    public int getMRU() {
        EnrichmentControllerBlockEntity c = mode == Mode.OUTPUT ? link.controller() : null;
        return c == null ? 0 : c.storage().getMRU();
    }

    @Override
    public void setMRU(int amount) {
    }

    @Override
    public int addMRU(int amount, boolean doAdd) {
        EnrichmentControllerBlockEntity c = mode == Mode.INPUT ? link.controller() : null;
        return c == null ? amount : c.storage().addMRU(amount, doAdd);
    }

    @Override
    public int extractMRU(int amount, boolean doExtract) {
        EnrichmentControllerBlockEntity c = mode == Mode.OUTPUT ? link.controller() : null;
        return c == null ? 0 : c.storage().extractMRU(amount, doExtract);
    }

    @Override
    public float getBalance() {
        EnrichmentControllerBlockEntity c = link.controller();
        return c == null ? MRUBalance.PURE : c.storage().getBalance();
    }

    @Override
    public void setBalance(float balance) {
        EnrichmentControllerBlockEntity c = link.controller();
        if (c != null) {
            c.storage().setBalance(balance);
        }
    }
}
