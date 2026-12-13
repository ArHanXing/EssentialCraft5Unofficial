package com.flameforge.essentialcraft5.entity.boss;

// 规矩按档位给，不按具体哪只怪写分支；小 Boss 谁打都算伤害，关键掉落另由 fair_kill 管
// 两档都进 #forge:bosses、divider_immune、mru_coil_immune，标签数据由各路登记
public enum BossTier {

    MINI(false),
    BOSS(true);

    private final boolean strict;

    BossTier(boolean strict) {
        this.strict = strict;
    }

    public boolean fightersOnly() {
        return strict;
    }

    public boolean usesBucket() {
        return strict;
    }

    public boolean effectImmune() {
        return strict;
    }

    public boolean environmentImmune() {
        return strict;
    }

    public boolean immovable() {
        return strict;
    }
}
