package com.flameforge.essentialcraft5.shim.common.util;

public enum TriState {
    TRUE, DEFAULT, FALSE;

    public boolean isTrue() {
        return this == TRUE;
    }

    public boolean isDefault() {
        return this == DEFAULT;
    }

    public boolean isFalse() {
        return this == FALSE;
    }
}
