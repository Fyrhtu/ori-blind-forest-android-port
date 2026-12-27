/* ThorCompanionBridge - thread-safe snapshots from Unity (OriPortThorCompanion.cs) to the Thor companion UI.
 * JNI class path: com/oriport/android/ThorCompanionBridge. No Android types here, so unit tests compile with javac.
 * When a main looper exists, listener callbacks run there; otherwise they run on the caller thread.
 * GPL-3.0-or-later. */
package com.oriport.android;

public final class ThorCompanionBridge {
    private ThorCompanionBridge() {}

    public static final byte HIDDEN = 0, DISCOVERED = 1, VISITED = 2;
    public static final byte ICON_COLLECTED = 1;

    public static final int ICON_SAVE = 1, ICON_HEALTH = 2, ICON_ENERGY = 3, ICON_ABILITY = 4,
            ICON_KEYSTONE = 5, ICON_MAPSTONE = 6, ICON_MAPSTONE_PICKUP = 7, ICON_DOOR = 8,
            ICON_BREAKABLE_WALL = 9, ICON_STOMPABLE_FLOOR = 10, ICON_OTHER = 11;

    public interface Listener {
        void onMapGeometry(MapGeometrySnapshot geometry);
        void onDynamicSnapshot(DynamicGameSnapshot snapshot);
    }

    public static final class FaceGeom {
        public final int id;
        public final float[] xy;
        public FaceGeom(int id, float[] xy) { this.id = id; this.xy = xy; }
    }

    public static final class AreaGeom {
        public final String id, name;
        public final FaceGeom[] faces;
        public AreaGeom(String id, String name, FaceGeom[] faces) {
            this.id = id; this.name = name; this.faces = faces;
        }
    }

    public static final class MapGeometrySnapshot {
        public final AreaGeom[] areas;
        public MapGeometrySnapshot(AreaGeom[] areas) { this.areas = areas == null ? new AreaGeom[0] : areas; }
        public int faceCount() {
            int n = 0;
            for (AreaGeom a : areas) n += a.faces.length;
            return n;
        }
    }

    public static final class MapIcon {
        public final float x, y;
        public final int kind;
        public final boolean collected;
        public MapIcon(float x, float y, int kind, boolean collected) {
            this.x = x; this.y = y; this.kind = kind; this.collected = collected;
        }
    }

    public static final class DynamicGameSnapshot {
        public final boolean gameplayActive;
        public final float health, maxHealth, energy, maxEnergy;
        public final int level, experience, experienceForNextLevel, skillPoints;
        public final int keystones, mapStones, completionPercent, deaths;
        public final float playTimeSeconds;
        public final int difficulty;
        public final int currentAreaIndex;
        public final String currentAreaName;
        public final float oriX, oriY;
        public final boolean faceLeft, oriActive;
        public final float soulX, soulY;
        public final boolean soulActive;
        public final long abilities;
        public final byte[] faceStates;
        public final MapIcon[] icons;

        public DynamicGameSnapshot(boolean gameplayActive, float health, float maxHealth, float energy, float maxEnergy,
                                   int level, int experience, int experienceForNextLevel, int skillPoints,
                                   int keystones, int mapStones, int completionPercent, int deaths, float playTimeSeconds,
                                   int difficulty, int currentAreaIndex, String currentAreaName,
                                   float oriX, float oriY, boolean faceLeft, boolean oriActive,
                                   float soulX, float soulY, boolean soulActive, long abilities,
                                   byte[] faceStates, MapIcon[] icons) {
            this.gameplayActive = gameplayActive;
            this.health = health; this.maxHealth = maxHealth;
            this.energy = energy; this.maxEnergy = maxEnergy;
            this.level = level; this.experience = experience;
            this.experienceForNextLevel = experienceForNextLevel; this.skillPoints = skillPoints;
            this.keystones = keystones; this.mapStones = mapStones;
            this.completionPercent = completionPercent; this.deaths = deaths;
            this.playTimeSeconds = playTimeSeconds; this.difficulty = difficulty;
            this.currentAreaIndex = currentAreaIndex;
            this.currentAreaName = currentAreaName == null ? "" : currentAreaName;
            this.oriX = oriX; this.oriY = oriY; this.faceLeft = faceLeft; this.oriActive = oriActive;
            this.soulX = soulX; this.soulY = soulY; this.soulActive = soulActive;
            this.abilities = abilities;
            this.faceStates = faceStates == null ? new byte[0] : faceStates;
            this.icons = icons == null ? new MapIcon[0] : icons;
        }

        public static DynamicGameSnapshot waiting() {
            return new DynamicGameSnapshot(false, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, -1, "",
                    0, 0, false, false, 0, 0, false, 0L, new byte[0], new MapIcon[0]);
        }
    }

    private static volatile Listener sListener;
    private static volatile MapGeometrySnapshot sGeometry = new MapGeometrySnapshot(new AreaGeom[0]);
    private static volatile DynamicGameSnapshot sDynamic = DynamicGameSnapshot.waiting();

    public static MapGeometrySnapshot geometry() { return sGeometry; }
    public static DynamicGameSnapshot snapshot() { return sDynamic; }

    public static void setListener(Listener listener) {
        sListener = listener;
        if (listener != null) {
            final MapGeometrySnapshot g = sGeometry;
            final DynamicGameSnapshot d = sDynamic;
            dispatch(() -> { listener.onMapGeometry(g); listener.onDynamicSnapshot(d); });
        }
    }

    /* JNI: area metadata + world-space face triangles (flat XY, 6 floats per triangle). */
    public static void setMapGeometry(String[] areaIds, String[] areaNames, int[] areaFaceCounts,
                                      int[] faceIds, int[] faceVertexCounts, float[] triangleXY) {
        MapGeometrySnapshot snap = buildGeometry(areaIds, areaNames, areaFaceCounts, faceIds, faceVertexCounts, triangleXY);
        sGeometry = snap;
        Listener l = sListener;
        if (l != null) dispatch(() -> l.onMapGeometry(snap));
    }

    /* JNI: live stats, fog bytes (one per face, geometry order) and spoiler-free icons. */
    public static void setDynamicSnapshot(boolean gameplayActive, float health, float maxHealth, float energy, float maxEnergy,
                                          int level, int experience, int experienceForNextLevel, int skillPoints,
                                          int keystones, int mapStones, int completionPercent, int deaths, float playTimeSeconds,
                                          int difficulty, int currentAreaIndex, String currentAreaName,
                                          float oriX, float oriY, boolean faceLeft, boolean oriActive,
                                          float soulX, float soulY, boolean soulActive, long abilities,
                                          byte[] faceStates, float[] iconXY, int[] iconKinds, byte[] iconFlags) {
        MapIcon[] icons = buildIcons(iconXY, iconKinds, iconFlags);
        DynamicGameSnapshot snap = new DynamicGameSnapshot(gameplayActive, health, maxHealth, energy, maxEnergy,
                level, experience, experienceForNextLevel, skillPoints, keystones, mapStones, completionPercent, deaths,
                playTimeSeconds, difficulty, currentAreaIndex, currentAreaName, oriX, oriY, faceLeft, oriActive,
                soulX, soulY, soulActive, abilities, faceStates, icons);
        sDynamic = snap;
        Listener l = sListener;
        if (l != null) dispatch(() -> l.onDynamicSnapshot(snap));
    }

    public static void clearGameplay() {
        setDynamicSnapshot(false, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, -1, "",
                0, 0, false, false, 0, 0, false, 0L, new byte[0], new float[0], new int[0], new byte[0]);
    }

    static MapGeometrySnapshot buildGeometry(String[] areaIds, String[] areaNames, int[] areaFaceCounts,
                                             int[] faceIds, int[] faceVertexCounts, float[] triangleXY) {
        if (areaIds == null) return new MapGeometrySnapshot(new AreaGeom[0]);
        int areas = areaIds.length;
        AreaGeom[] out = new AreaGeom[areas];
        int faceAt = 0, xyAt = 0;
        for (int a = 0; a < areas; a++) {
            int faces = areaFaceCounts != null && a < areaFaceCounts.length ? Math.max(0, areaFaceCounts[a]) : 0;
            FaceGeom[] fg = new FaceGeom[faces];
            for (int f = 0; f < faces; f++) {
                int id = faceIds != null && faceAt < faceIds.length ? faceIds[faceAt] : f;
                int verts = faceVertexCounts != null && faceAt < faceVertexCounts.length ? Math.max(0, faceVertexCounts[faceAt]) : 0;
                int floats = verts * 2;
                float[] xy = new float[floats];
                if (triangleXY != null && xyAt + floats <= triangleXY.length)
                    System.arraycopy(triangleXY, xyAt, xy, 0, floats);
                xyAt += floats;
                fg[f] = new FaceGeom(id, xy);
                faceAt++;
            }
            String id = areaIds[a] == null ? "" : areaIds[a];
            String name = areaNames != null && a < areaNames.length && areaNames[a] != null && areaNames[a].length() > 0
                    ? areaNames[a] : id;
            out[a] = new AreaGeom(id, name, fg);
        }
        return new MapGeometrySnapshot(out);
    }

    static MapIcon[] buildIcons(float[] iconXY, int[] iconKinds, byte[] iconFlags) {
        if (iconXY == null || iconKinds == null) return new MapIcon[0];
        int n = Math.min(iconKinds.length, iconXY.length / 2);
        MapIcon[] icons = new MapIcon[n];
        for (int i = 0; i < n; i++) {
            boolean collected = iconFlags != null && i < iconFlags.length && (iconFlags[i] & ICON_COLLECTED) != 0;
            icons[i] = new MapIcon(iconXY[i * 2], iconXY[i * 2 + 1], iconKinds[i], collected);
        }
        return icons;
    }

    static void dispatch(Runnable r) {
        try {
            Class<?> looperCls = Class.forName("android.os.Looper");
            Object main = looperCls.getMethod("getMainLooper").invoke(null);
            if (main != null) {
                Object my = looperCls.getMethod("myLooper").invoke(null);
                if (main.equals(my)) { r.run(); return; }
                Class<?> handlerCls = Class.forName("android.os.Handler");
                Object handler = handlerCls.getConstructor(looperCls).newInstance(main);
                handlerCls.getMethod("post", Runnable.class).invoke(handler, r);
                return;
            }
        } catch (Throwable ignored) { }
        r.run();
    }
}
