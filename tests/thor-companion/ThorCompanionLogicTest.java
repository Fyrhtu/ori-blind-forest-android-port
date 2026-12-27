/* Pure-Java tests for the Thor companion: bitmask, skill-tree lanes, snapshot storage, map transform.
 * Run: javac && java, no Android SDK. GPL-3.0-or-later. */
import com.oriport.android.ThorAbilityBits;
import com.oriport.android.ThorCompanionBridge;
import com.oriport.android.ThorMapTransform;

public class ThorCompanionLogicTest {
    static int fails;

    public static void main(String[] args) {
        testBitmaskAndLanes();
        testBridgeStorage();
        testMapTransform();
        if (fails > 0) {
            System.err.println(fails + " failure(s)");
            System.exit(1);
        }
        System.out.println("ThorCompanionLogicTest: all checks passed");
    }

    static void testBitmaskAndLanes() {
        check(ThorAbilityBits.COUNT == 43, "43 abilities");
        check(ThorAbilityBits.NAMES.length == 43, "43 names");
        long mask = 0;
        for (int i = 0; i < 43; i++) {
            check(!ThorAbilityBits.has(mask, i), "bit " + i + " starts off");
            mask = ThorAbilityBits.with(mask, i, true);
            check(ThorAbilityBits.has(mask, i), "bit " + i + " turns on");
        }
        check(ThorAbilityBits.has(mask, ThorAbilityBits.SPIRIT_FLAME), "Spirit Flame bit");
        check(ThorAbilityBits.has(mask, ThorAbilityBits.GRENADE_EFFICIENCY), "last ability bit");
        check(!ThorAbilityBits.has(mask, 43), "bit 43 stays unused");

        check(ThorAbilityBits.ENERGY_LANE.length == 10, "Energy lane size");
        check(ThorAbilityBits.UTILITY_LANE.length == 10, "Utility lane size");
        check(ThorAbilityBits.COMBAT_LANE.length == 10, "Combat lane size");
        check(ThorAbilityBits.unlockedCount(0, ThorAbilityBits.ENERGY_LANE) == 0, "Energy empty");
        long energy = 0;
        for (int bit : ThorAbilityBits.ENERGY_LANE) energy = ThorAbilityBits.with(energy, bit, true);
        check(ThorAbilityBits.unlockedCount(energy, ThorAbilityBits.ENERGY_LANE) == 10, "Energy full");
        check(ThorAbilityBits.unlockedCount(energy, ThorAbilityBits.UTILITY_LANE) == 0, "Utility still empty");
        check(ThorAbilityBits.unlockedCount(energy, ThorAbilityBits.COMBAT_LANE) == 0, "Combat still empty");
        long util = ThorAbilityBits.with(0, ThorAbilityBits.REKINDLE, true);
        check(ThorAbilityBits.unlockedCount(util, ThorAbilityBits.UTILITY_LANE) == 1, "Utility Rekindle");
        long combat = ThorAbilityBits.with(0, ThorAbilityBits.ULTRA_SPLIT_FLAME, true);
        check(ThorAbilityBits.unlockedCount(combat, ThorAbilityBits.COMBAT_LANE) == 1, "Combat Ultra Split");
        check(ThorAbilityBits.CORE.length >= 8, "core ability badges");
    }

    static void testBridgeStorage() {
        ThorCompanionBridge.setMapGeometry(
                new String[]{"glades", "ginso"},
                new String[]{"Sunken Glades", ""},
                new int[]{1, 1},
                new int[]{7, 9},
                new int[]{3, 3},
                new float[]{0, 0, 2, 0, 0, 2, 10, 10, 12, 10, 10, 12});
        ThorCompanionBridge.MapGeometrySnapshot g = ThorCompanionBridge.geometry();
        check(g.areas.length == 2, "two areas stored");
        check("Sunken Glades".equals(g.areas[0].name), "area name kept");
        check("ginso".equals(g.areas[1].name), "empty name falls back to id");
        check(g.faceCount() == 2, "two faces stored");
        check(g.areas[0].faces[0].id == 7, "face id");
        check(g.areas[0].faces[0].xy.length == 6, "one triangle");

        final int[] calls = {0};
        ThorCompanionBridge.setListener(new ThorCompanionBridge.Listener() {
            @Override public void onMapGeometry(ThorCompanionBridge.MapGeometrySnapshot geometry) { calls[0]++; }
            @Override public void onDynamicSnapshot(ThorCompanionBridge.DynamicGameSnapshot snapshot) { calls[0]++; }
        });
        check(calls[0] >= 2, "listener gets current snapshots");

        long abilities = ThorAbilityBits.with(0, ThorAbilityBits.DASH, true);
        ThorCompanionBridge.setDynamicSnapshot(true, 8, 12, 2, 3, 4, 10, 40, 2, 1, 3, 17, 5, 125f,
                1, 0, "Sunken Glades", 1.5f, 2.5f, true, true, 3f, 4f, true, abilities,
                new byte[]{2, 1}, new float[]{1f, 2f, 3f, 4f}, new int[]{1, 2}, new byte[]{0, 1});
        ThorCompanionBridge.DynamicGameSnapshot s = ThorCompanionBridge.snapshot();
        check(s.gameplayActive, "gameplay active");
        check(s.skillPoints == 2, "unspent ability points");
        check(s.faceLeft, "facing");
        check(s.soulActive, "soul link");
        check(ThorAbilityBits.has(s.abilities, ThorAbilityBits.DASH), "dash in snapshot");
        check(s.faceStates.length == 2 && s.faceStates[0] == 2, "fog bytes");
        check(s.icons.length == 2 && s.icons[1].collected, "icon collected flag");
        ThorCompanionBridge.clearGameplay();
        check(!ThorCompanionBridge.snapshot().gameplayActive, "clearGameplay");
        ThorCompanionBridge.setListener(null);
    }

    static void testMapTransform() {
        ThorMapTransform xf = new ThorMapTransform();
        xf.setView(200, 100);
        xf.boundsOf(new float[0], 0);
        check(xf.empty, "empty bounds");
        xf.fit();
        check(!Float.isNaN(xf.scale) && xf.scale > 0, "empty fit still has a scale");

        xf.boundsOf(null, 0);
        xf.fit();
        float[] origin = xf.toView(0, 0);
        check(Math.abs(origin[0] - 100) < 0.01f && Math.abs(origin[1] - 50) < 0.01f, "empty fit centres the origin");

        /* Hidden-only: no discovered vertices were included, so bounds stay empty and fit uses the unit square. */
        ThorMapTransform hidden = new ThorMapTransform();
        hidden.setView(100, 100);
        hidden.fit();
        check(hidden.empty, "hidden-only starts empty");

        ThorMapTransform yflip = new ThorMapTransform();
        yflip.setView(200, 200);
        yflip.include(0, 0);
        yflip.include(10, 10);
        yflip.fit();
        float[] low = yflip.toView(5, 0);
        float[] high = yflip.toView(5, 10);
        check(high[1] < low[1], "Unity +Y maps to Android smaller Y (up the screen)");
        float[] mid = yflip.toView(5, 5);
        check(Math.abs(yflip.toWorldX(mid[0]) - 5) < 0.01f, "round-trip X");
        check(Math.abs(yflip.toWorldY(mid[1]) - 5) < 0.01f, "round-trip Y");

        yflip.panBy(10, -4);
        float[] panned = yflip.toView(5, 5);
        check(Math.abs(panned[0] - (mid[0] + 10)) < 0.01f, "pan X");
        yflip.centerOn(5, 5);
        float[] centred = yflip.toView(5, 5);
        check(Math.abs(centred[0] - 100) < 0.5f && Math.abs(centred[1] - 100) < 0.5f, "centerOn");
        float before = yflip.scale;
        yflip.zoomBy(2f, 100, 100);
        check(yflip.scale > before, "zoom in");
    }

    static void check(boolean ok, String what) {
        if (!ok) { fails++; System.err.println("FAIL " + what); }
    }
}
