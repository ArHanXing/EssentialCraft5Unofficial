package com.flameforge.essentialcraft5.shim.common.world;

public final class ModifiableBiomeInfo {
    private ModifiableBiomeInfo() {
    }

    public static final class BiomeInfo {
        private BiomeInfo() {
        }

        public record Builder(MobSpawnSettingsBuilder getMobSpawnSettings) {
        }
    }
}
