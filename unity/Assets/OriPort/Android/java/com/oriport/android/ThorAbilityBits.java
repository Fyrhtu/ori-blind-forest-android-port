/* ThorAbilityBits - the 43 PlayerAbilities bits and the three Definitive Edition skill-tree lanes.
 * Pure Java: no Android types, so the companion tests can run with javac alone.
 * Bit order matches OriPortThorCompanion.cs (named PlayerAbilities fields, never Abilities[]).
 * GPL-3.0-or-later. */
package com.oriport.android;

public final class ThorAbilityBits {
    private ThorAbilityBits() {}

    public static final int COUNT = 43;

    public static final int BASH = 0, CHARGE_FLAME = 1, WALL_JUMP = 2, STOMP = 3, DOUBLE_JUMP = 4,
            CHARGE_JUMP = 5, MAGNET = 6, ULTRA_MAGNET = 7, CLIMB = 8, GLIDE = 9, SPIRIT_FLAME = 10,
            RAPID_FIRE = 11, SOUL_EFFICIENCY = 12, WATER_BREATH = 13, CHARGE_FLAME_BLAST = 14,
            CHARGE_FLAME_BURN = 15, DOUBLE_JUMP_UPGRADE = 16, BASH_BUFF = 17, ULTRA_DEFENSE = 18,
            HEALTH_EFFICIENCY = 19, SENSE = 20, STOMP_UPGRADE = 21, QUICK_FLAME = 22, MAP_MARKERS = 23,
            ENERGY_EFFICIENCY = 24, HEALTH_MARKERS = 25, ENERGY_MARKERS = 26, ABILITY_MARKERS = 27,
            REKINDLE = 28, REGROUP = 29, CHARGE_FLAME_EFFICIENCY = 30, ULTRA_SOUL_FLAME = 31,
            SOUL_FLAME_EFFICIENCY = 32, SPLIT_FLAME_UPGRADE = 33, SPARK_FLAME = 34, CINDER_FLAME = 35,
            ULTRA_SPLIT_FLAME = 36, DASH = 37, GRENADE = 38, GRENADE_UPGRADE = 39, CHARGE_DASH = 40,
            AIR_DASH = 41, GRENADE_EFFICIENCY = 42;

    public static final String[] NAMES = {
            "Bash", "Charge Flame", "Wall Jump", "Stomp", "Double Jump", "Charge Jump", "Magnet",
            "Ultra Magnet", "Climb", "Glide", "Spirit Flame", "Rapid Flame", "Spirit Efficiency",
            "Water Breath", "Charge Flame Blast", "Charge Flame Burn", "Triple Jump", "Ultra Bash",
            "Ultra Defense", "Life Efficiency", "Sense", "Ultra Stomp", "Quick Flame", "Map Markers",
            "Energy Efficiency", "Life Markers", "Energy Markers", "Ability Markers", "Rekindle",
            "Regroup", "Charge Flame Efficiency", "Ultra Soul Link", "Soul Link Efficiency",
            "Split Flame", "Spark Flame", "Cinder Flame", "Ultra Split Flame", "Dash", "Light Burst",
            "Ultra Light Burst", "Charge Dash", "Air Dash", "Light Burst Efficiency"
    };

    /* Core movement / combat pickups shown as badges (not skill-tree purchases). */
    public static final int[] CORE = {
            SPIRIT_FLAME, WALL_JUMP, CHARGE_FLAME, DOUBLE_JUMP, BASH, STOMP, CHARGE_JUMP, GLIDE, CLIMB,
            DASH, GRENADE
    };

    /* SkillTreeLaneLogic.SkillTreeType: Energy, Utility, Combat. Energy is the purple Efficiency branch. */
    public static final int[] ENERGY_LANE = {
            MAGNET, MAP_MARKERS, HEALTH_EFFICIENCY, ULTRA_MAGNET, ENERGY_EFFICIENCY, ABILITY_MARKERS,
            SOUL_EFFICIENCY, HEALTH_MARKERS, ENERGY_MARKERS, SENSE
    };
    public static final int[] UTILITY_LANE = {
            REKINDLE, REGROUP, CHARGE_FLAME_EFFICIENCY, AIR_DASH, ULTRA_SOUL_FLAME, CHARGE_DASH,
            WATER_BREATH, SOUL_FLAME_EFFICIENCY, DOUBLE_JUMP_UPGRADE, ULTRA_DEFENSE
    };
    public static final int[] COMBAT_LANE = {
            QUICK_FLAME, SPARK_FLAME, CHARGE_FLAME_BURN, SPLIT_FLAME_UPGRADE, GRENADE_UPGRADE,
            CINDER_FLAME, STOMP_UPGRADE, RAPID_FIRE, CHARGE_FLAME_BLAST, ULTRA_SPLIT_FLAME
    };

    public static boolean has(long mask, int bit) {
        return bit >= 0 && bit < 64 && (mask & (1L << bit)) != 0;
    }

    public static long with(long mask, int bit, boolean on) {
        if (bit < 0 || bit >= 64) return mask;
        return on ? mask | (1L << bit) : mask & ~(1L << bit);
    }

    public static int unlockedCount(long mask, int[] lane) {
        int n = 0;
        for (int bit : lane) if (has(mask, bit)) n++;
        return n;
    }
}
