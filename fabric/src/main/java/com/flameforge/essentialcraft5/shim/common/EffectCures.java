package com.flameforge.essentialcraft5.shim.common;

import java.util.Set;

public final class EffectCures {
    public static final EffectCure MILK = new EffectCure("milk");
    public static final EffectCure HONEY = new EffectCure("honey");
    public static final EffectCure PROTECTED_BY_TOTEM = new EffectCure("protected_by_totem");
    public static final Set<EffectCure> DEFAULT_CURES = Set.of(MILK, PROTECTED_BY_TOTEM);

    private EffectCures() {
    }
}
