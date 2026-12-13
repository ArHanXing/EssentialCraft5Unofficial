package com.flameforge.essentialcraft5.espe;

// 原作所有面（含 null）都完整开放，米斯莱熔炉因此能被别人抽走 ESPE；移植后熔炉用 INSERT
public enum ESPEAccess {
    NONE(false, false),
    INSERT(true, false),
    EXTRACT(false, true),
    // 原作的默认
    BOTH(true, true);

    public final boolean canInsert;
    public final boolean canExtract;

    ESPEAccess(boolean canInsert, boolean canExtract) {
        this.canInsert = canInsert;
        this.canExtract = canExtract;
    }
}
