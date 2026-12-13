package com.flameforge.essentialcraft5.shim.curios;

import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketSlots;

public final class TrinketSlotsTest {
    public static void main(String[] args) {
        check(TrinketSlots.identifier("hand/ring").equals("ring"));
        check(TrinketSlots.identifier("offhand/ring").equals("ring"));
        check(TrinketSlots.identifier("legs/belt").equals("belt"));
        check(TrinketSlots.identifier("chest/necklace").equals("necklace"));
        check(TrinketSlots.identifier("head/ring").equals("head/ring"));
        for (String key : new String[] {"ring", "belt", "necklace", "feet/shoes"}) {
            check(TrinketSlots.identifier(TrinketSlots.path(key)).equals(key));
        }
        for (int main = 0; main <= 8; main++) {
            for (int off = 0; off <= 8; off++) {
                boolean[] seen = new boolean[main + off];
                check(TrinketSlots.ringCell(-1, main, off) == null);
                check(TrinketSlots.ringCell(seen.length, main, off) == null);
                for (boolean secondary : new boolean[] {false, true}) {
                    for (int i = 0; i < (secondary ? off : main); i++) {
                        int index = TrinketSlots.ringIndex(secondary, i, main, off);
                        check(index >= 0 && index < seen.length && !seen[index]);
                        if (i == 0) {
                            check(index == (secondary && main > 0 ? 1 : 0));
                        }
                        var physical = TrinketSlots.ringCell(index, main, off);
                        check(physical != null && physical.offhand() == secondary && physical.index() == i);
                        seen[index] = true;
                    }
                }
                for (boolean visited : seen) {
                    check(visited);
                }
            }
        }
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
