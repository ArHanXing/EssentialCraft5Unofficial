package com.flameforge.essentialcraft5.compat.curio;

import java.util.List;
import java.util.regex.Pattern;

import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketSeal;
import net.fabricmc.loader.api.FabricLoader;

public final class CurioSealMixinStatus {
    public enum Gate {
        UNKNOWN,
        ACCEPTED,
        REJECTED
    }

    private static final Pattern SUPPORTED = Pattern.compile("^3\\.10(?:\\D.*)?$");
    private static volatile Gate gate = Gate.UNKNOWN;
    private static volatile String version = "";
    private static volatile List<String> missing = List.of("Trinkets hooks have not been checked");

    private CurioSealMixinStatus() {
    }

    static void verifyVersion() {
        version = FabricLoader.getInstance().getModContainer("trinkets")
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("");
        if (!SUPPORTED.matcher(version).matches()) {
            missing = List.of("Unsupported Trinkets version " + version);
            gate = Gate.REJECTED;
            return;
        }
        try {
            missing = TrinketSeal.missingHooks();
        } catch (LinkageError error) {
            missing = List.of(error.toString());
        }
        gate = Gate.ACCEPTED;
    }

    public static Gate gate() {
        return gate;
    }

    public static String curiosVersion() {
        return version;
    }

    public static boolean allApplied() {
        return gate == Gate.ACCEPTED && missing.isEmpty();
    }

    public static List<String> problems() {
        return missing;
    }
}
