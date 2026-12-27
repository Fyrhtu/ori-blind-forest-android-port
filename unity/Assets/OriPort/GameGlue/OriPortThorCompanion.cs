// OriPort game glue. GPL-3.0-or-later.
// AYN Thor dual-screen companion: reads Ori's map cages, fog, icons and stats, and pushes snapshots to
// com.oriport.android.ThorCompanionBridge through AndroidJNI. No-op off Android or when the Java class is missing.
// Geometry is sent when RuntimeAreas change; live state is polled at 4 Hz. Every game read is null-guarded.
using System;
using System.Collections.Generic;
using Game;
using UnityEngine;

public class OriPortThorCompanion : MonoBehaviour
{
    const float PollSeconds = 0.25f;
    const string BridgeClass = "com/oriport/android/ThorCompanionBridge";

    // JNI: setMapGeometry(String[], String[], int[], int[], int[], float[])
    //      setDynamicSnapshot(boolean, float, float, float, float, int, int, int, int, int, int, int, int, float,
    //                         int, int, String, float, float, boolean, boolean, float, float, boolean, long,
    //                         byte[], float[], int[], byte[])
    //      clearGameplay()
    const string GeomSig = "([Ljava/lang/String;[Ljava/lang/String;[I[I[I[F)V";
    const string DynSig = "(ZFFFFIIIIIIIIIFIILjava/lang/String;FFZZFFZJ[B[F[I[B)V";

    static IntPtr s_class, s_geom, s_dyn, s_clear;
    static bool s_jniTried, s_jniOk, s_loggedFail;

    float m_next;
    int m_geomKey = int.MinValue;
    int[] m_faceCounts;
    bool m_failed;

    public static void Install()
    {
        var go = new GameObject("OriPort Thor companion");
        DontDestroyOnLoad(go);
        go.AddComponent<OriPortThorCompanion>();
    }

    void Update()
    {
        if (Time.unscaledTime < m_next) return;
        m_next = Time.unscaledTime + PollSeconds;
        try { Tick(); }
        catch (Exception e)
        {
            if (!m_failed) { m_failed = true; Debug.LogWarning("[OriPort] Thor companion: " + e.Message); }
            TryClear();
        }
    }

    void Tick()
    {
        if (Application.platform != RuntimePlatform.Android) return;
        if (!EnsureJni()) return;

        var world = GameWorld.Instance;
        var sein = Characters.Sein;
        bool playing = world != null && sein != null && sein.Active;
        if (!playing)
        {
            TryClear();
            m_geomKey = int.MinValue;
            return;
        }

        int key = GeometryKey(world);
        if (key != m_geomKey)
        {
            PushGeometry(world);
            m_geomKey = key;
        }
        PushDynamic(world, sein);
    }

    static int GeometryKey(GameWorld world)
    {
        try
        {
            var areas = world.RuntimeAreas;
            if (areas == null) return 0;
            int h = areas.Count * 397;
            for (int i = 0; i < areas.Count; i++)
            {
                var a = areas[i];
                if (a == null || a.Area == null) continue;
                h = h * 31 + (a.Area.AreaIdentifier == null ? 0 : a.Area.AreaIdentifier.GetHashCode());
                var cage = a.Area.CageStructureTool;
                h = h * 31 + (cage != null && cage.Faces != null ? cage.Faces.Count : 0);
            }
            return h;
        }
        catch { return 0; }
    }

    void PushGeometry(GameWorld world)
    {
        var areas = world.RuntimeAreas;
        int n = areas == null ? 0 : areas.Count;
        var ids = new string[n];
        var names = new string[n];
        var faceCounts = new int[n];
        var faceIds = new List<int>();
        var vertCounts = new List<int>();
        var xy = new List<float>();

        for (int i = 0; i < n; i++)
        {
            ids[i] = "";
            names[i] = "";
            faceCounts[i] = 0;
            int faceIdsAt = faceIds.Count, vertAt = vertCounts.Count, xyAt = xy.Count;
            try
            {
                var runtime = areas[i];
                if (runtime == null || runtime.Area == null) continue;
                var area = runtime.Area;
                ids[i] = area.AreaIdentifier ?? "";
                names[i] = string.IsNullOrEmpty(area.AreaNameString) ? ids[i] : area.AreaNameString;
                var cage = area.CageStructureTool;
                if (cage == null || cage.Faces == null) continue;
                var matrix = cage.transform.localToWorldMatrix;
                int added = 0;
                for (int f = 0; f < cage.Faces.Count; f++)
                {
                    var face = cage.Faces[f];
                    // One geometry entry per face, including a zero-triangle placeholder, so ReadFog's
                    // per-face bytes stay aligned with this list.
                    if (face == null || face.Triangles == null || face.Vertices == null)
                    {
                        faceIds.Add(face != null ? face.ID : 0);
                        vertCounts.Add(0);
                        added++;
                        continue;
                    }
                    int tris = face.Triangles.Count / 3;
                    int verts = tris * 3;
                    faceIds.Add(face.ID);
                    vertCounts.Add(verts);
                    for (int t = 0; t < verts; t++)
                    {
                        int tri = face.Triangles[t];
                        int vi = face.Vertices[tri];
                        Vector3 local = cage.VertexByIndex(vi).Position;
                        Vector3 w = matrix.MultiplyPoint(local);
                        xy.Add(w.x);
                        xy.Add(w.y);
                    }
                    added++;
                }
                faceCounts[i] = added;
            }
            catch (Exception e)
            {
                if (faceIds.Count > faceIdsAt) faceIds.RemoveRange(faceIdsAt, faceIds.Count - faceIdsAt);
                if (vertCounts.Count > vertAt) vertCounts.RemoveRange(vertAt, vertCounts.Count - vertAt);
                if (xy.Count > xyAt) xy.RemoveRange(xyAt, xy.Count - xyAt);
                faceCounts[i] = 0;
                Debug.LogWarning("[OriPort] Thor geometry area " + i + ": " + e.Message);
            }
        }

        m_faceCounts = faceCounts;
        CallGeom(ids, names, faceCounts, faceIds.ToArray(), vertCounts.ToArray(), xy.ToArray());
    }

    void PushDynamic(GameWorld world, SeinCharacter sein)
    {
        float health = 0, maxHealth = 0, energy = 0, maxEnergy = 0;
        int level = 0, xp = 0, xpNext = 1, skill = 0, keys = 0, maps = 0, completion = 0, deaths = 0, difficulty = 0;
        float play = 0;
        int areaIndex = -1;
        string areaName = "";
        float oriX = 0, oriY = 0, soulX = 0, soulY = 0;
        bool faceLeft = false, oriActive = false, soulActive = false;
        long abilities = 0;

        try { oriActive = sein.Active; } catch { }
        try { var p = sein.Position; oriX = p.x; oriY = p.y; } catch { }
        try { faceLeft = sein.FaceLeft; } catch { }
        try
        {
            if (sein.Mortality != null && sein.Mortality.Health != null)
            {
                health = sein.Mortality.Health.Amount;
                maxHealth = sein.Mortality.Health.MaxHealth;
            }
        }
        catch { }
        try
        {
            if (sein.Energy != null) { energy = sein.Energy.Current; maxEnergy = sein.Energy.Max; }
        }
        catch { }
        try
        {
            if (sein.Level != null)
            {
                level = sein.Level.Current;
                xp = sein.Level.Experience;
                xpNext = Math.Max(1, sein.Level.ExperienceForNextLevel);
                skill = sein.Level.SkillPoints;
            }
        }
        catch { }
        try
        {
            if (sein.Inventory != null) { keys = sein.Inventory.Keystones; maps = sein.Inventory.MapStones; }
        }
        catch { }
        try
        {
            if (sein.SoulFlame != null && sein.SoulFlame.SoulFlameExists)
            {
                soulActive = true;
                var sp = sein.SoulFlame.SoulFlamePosition;
                soulX = sp.x; soulY = sp.y;
            }
        }
        catch { }
        try { abilities = PackAbilities(sein.PlayerAbilities); } catch { }
        try { completion = world.CompletionPercentage; } catch { }
        try
        {
            if (world.CurrentArea != null)
            {
                areaIndex = world.RuntimeAreas != null ? world.RuntimeAreas.IndexOf(world.CurrentArea) : -1;
                if (world.CurrentArea.Area != null)
                    areaName = string.IsNullOrEmpty(world.CurrentArea.Area.AreaNameString)
                        ? (world.CurrentArea.Area.AreaIdentifier ?? "")
                        : world.CurrentArea.Area.AreaNameString;
            }
        }
        catch { }
        try
        {
            if (GameController.Instance != null && GameController.Instance.Timer != null)
                play = GameController.Instance.Timer.CurrentTime;
        }
        catch { }
        try { deaths = SeinDeathCounter.Count; } catch { }
        try
        {
            if (DifficultyController.Instance != null) difficulty = (int)DifficultyController.Instance.Difficulty;
        }
        catch { }

        byte[] fog = ReadFog(world, m_faceCounts);
        float[] iconXY;
        int[] iconKinds;
        byte[] iconFlags;
        ReadIcons(world, sein, out iconXY, out iconKinds, out iconFlags);

        CallDyn(true, health, maxHealth, energy, maxEnergy, level, xp, xpNext, skill, keys, maps, completion, deaths, play,
            difficulty, areaIndex, areaName ?? "", oriX, oriY, faceLeft, oriActive, soulX, soulY, soulActive, abilities,
            fog, iconXY, iconKinds, iconFlags);
    }

    static long PackAbilities(PlayerAbilities has)
    {
        if (has == null) return 0;
        long m = 0;
        m = Bit(m, 0, has.Bash);
        m = Bit(m, 1, has.ChargeFlame);
        m = Bit(m, 2, has.WallJump);
        m = Bit(m, 3, has.Stomp);
        m = Bit(m, 4, has.DoubleJump);
        m = Bit(m, 5, has.ChargeJump);
        m = Bit(m, 6, has.Magnet);
        m = Bit(m, 7, has.UltraMagnet);
        m = Bit(m, 8, has.Climb);
        m = Bit(m, 9, has.Glide);
        m = Bit(m, 10, has.SpiritFlame);
        m = Bit(m, 11, has.RapidFire);
        m = Bit(m, 12, has.SoulEfficiency);
        m = Bit(m, 13, has.WaterBreath);
        m = Bit(m, 14, has.ChargeFlameBlast);
        m = Bit(m, 15, has.ChargeFlameBurn);
        m = Bit(m, 16, has.DoubleJumpUpgrade);
        m = Bit(m, 17, has.BashBuff);
        m = Bit(m, 18, has.UltraDefense);
        m = Bit(m, 19, has.HealthEfficiency);
        m = Bit(m, 20, has.Sense);
        m = Bit(m, 21, has.StompUpgrade);
        m = Bit(m, 22, has.QuickFlame);
        m = Bit(m, 23, has.MapMarkers);
        m = Bit(m, 24, has.EnergyEfficiency);
        m = Bit(m, 25, has.HealthMarkers);
        m = Bit(m, 26, has.EnergyMarkers);
        m = Bit(m, 27, has.AbilityMarkers);
        m = Bit(m, 28, has.Rekindle);
        m = Bit(m, 29, has.Regroup);
        m = Bit(m, 30, has.ChargeFlameEfficiency);
        m = Bit(m, 31, has.UltraSoulFlame);
        m = Bit(m, 32, has.SoulFlameEfficiency);
        m = Bit(m, 33, has.SplitFlameUpgrade);
        m = Bit(m, 34, has.SparkFlame);
        m = Bit(m, 35, has.CinderFlame);
        m = Bit(m, 36, has.UltraSplitFlame);
        m = Bit(m, 37, has.Dash);
        m = Bit(m, 38, has.Grenade);
        m = Bit(m, 39, has.GrenadeUpgrade);
        m = Bit(m, 40, has.ChargeDash);
        m = Bit(m, 41, has.AirDash);
        m = Bit(m, 42, has.GrenadeEfficiency);
        return m;
    }

    static long Bit(long mask, int bit, CharacterAbility ability)
    {
        try { return ability != null && ability.HasAbility ? mask | (1L << bit) : mask; }
        catch { return mask; }
    }

    static byte[] ReadFog(GameWorld world, int[] faceCounts)
    {
        var list = new List<byte>();
        try
        {
            var areas = world.RuntimeAreas;
            if (areas == null) return list.ToArray();
            for (int i = 0; i < areas.Count; i++)
            {
                int want = faceCounts != null && i < faceCounts.Length ? faceCounts[i] : -1;
                if (want == 0) continue;
                var runtime = areas[i];
                if (runtime == null || runtime.Area == null || runtime.Area.CageStructureTool == null
                    || runtime.Area.CageStructureTool.Faces == null) continue;
                var faces = runtime.Area.CageStructureTool.Faces;
                int n = want < 0 ? faces.Count : Math.Min(want, faces.Count);
                for (int f = 0; f < n; f++)
                {
                    byte state = 0;
                    try
                    {
                        var face = faces[f];
                        if (face != null) state = (byte)runtime.GetFaceState(face.ID);
                    }
                    catch { }
                    list.Add(state);
                }
            }
        }
        catch { }
        return list.ToArray();
    }

    static void ReadIcons(GameWorld world, SeinCharacter sein, out float[] xy, out int[] kinds, out byte[] flags)
    {
        var xs = new List<float>();
        var ks = new List<int>();
        var fs = new List<byte>();
        try
        {
            var areas = world.RuntimeAreas;
            var abilities = sein != null ? sein.PlayerAbilities : null;
            if (areas != null)
            {
                for (int i = 0; i < areas.Count; i++)
                {
                    var runtime = areas[i];
                    if (runtime == null || runtime.Area == null || runtime.Icons == null) continue;
                    var authored = runtime.Area.Icons;
                    for (int k = 0; k < runtime.Icons.Count; k++)
                    {
                        try
                        {
                            var runtimeIcon = runtime.Icons[k];
                            if (runtimeIcon == null) continue;
                            GameWorldArea.WorldMapIcon authoredIcon = FindAuthored(authored, runtimeIcon.Guid);
                            WorldMapIconType shown = runtimeIcon.Icon;
                            if (shown == WorldMapIconType.Invisible && authoredIcon != null) shown = authoredIcon.Icon;
                            if (shown == WorldMapIconType.Invisible) continue;
                            if (!IconVisible(world, runtime, runtimeIcon, authoredIcon, abilities)) continue;
                            bool collected = authoredIcon != null && runtimeIcon.Icon != authoredIcon.Icon;
                            xs.Add(runtimeIcon.Position.x);
                            xs.Add(runtimeIcon.Position.y);
                            ks.Add(KindOf(shown));
                            fs.Add((byte)(collected || IsOpened(runtimeIcon.Icon) ? 1 : 0));
                        }
                        catch { }
                    }
                }
            }
        }
        catch { }
        xy = xs.ToArray();
        kinds = ks.ToArray();
        flags = fs.ToArray();
    }

    static GameWorldArea.WorldMapIcon FindAuthored(List<GameWorldArea.WorldMapIcon> authored, MoonGuid guid)
    {
        if (authored == null) return null;
        for (int i = 0; i < authored.Count; i++)
            if (authored[i] != null && authored[i].Guid == guid) return authored[i];
        return null;
    }

    static bool IconVisible(GameWorld world, RuntimeGameWorldArea runtime, RuntimeWorldMapIcon icon,
                            GameWorldArea.WorldMapIcon authored, PlayerAbilities abilities)
    {
        bool sense = Has(abilities, abilities != null ? abilities.Sense : null);
        bool revealed = false;
        try { revealed = world.IconRevealed(icon.Guid); } catch { }

        bool hidden = true;
        try
        {
            var cage = runtime.Area != null ? runtime.Area.CageStructureTool : null;
            if (cage != null)
            {
                Vector3 local = cage.transform.InverseTransformPoint(icon.Position);
                var face = cage.FindFaceAtPositionFaster(local);
                hidden = face == null || !runtime.FaceIsDiscoveredOrVisited(face.ID);
            }
        }
        catch { hidden = true; }
        if (hidden && !revealed && !sense) return false;

        WorldMapIconType type = authored != null ? authored.Icon : icon.Icon;
        if (type == WorldMapIconType.EnergyUpgrade && !Has(abilities, abilities != null ? abilities.EnergyMarkers : null))
            return false;
        if (type == WorldMapIconType.HealthUpgrade && !Has(abilities, abilities != null ? abilities.HealthMarkers : null))
            return false;
        if (type == WorldMapIconType.AbilityPoint && !Has(abilities, abilities != null ? abilities.AbilityMarkers : null))
            return false;

        if (!Has(abilities, abilities != null ? abilities.MapMarkers : null)) return false;

        bool secret = icon.IsSecret || (authored != null && authored.IsSecret);
        if (secret && !sense) return false;
        return true;
    }

    static bool Has(PlayerAbilities abilities, CharacterAbility ability)
    {
        try { return abilities != null && ability != null && ability.HasAbility; }
        catch { return false; }
    }

    static bool IsOpened(WorldMapIconType icon)
    {
        return icon == WorldMapIconType.BreakableWallBroken || icon == WorldMapIconType.StompableFloorBroken
            || icon == WorldMapIconType.KeystoneDoorOpen || icon == WorldMapIconType.EnergyGateOpen
            || icon == WorldMapIconType.Invisible;
    }

    static int KindOf(WorldMapIconType icon)
    {
        switch (icon)
        {
            case WorldMapIconType.SavePedestal: return 1;
            case WorldMapIconType.HealthUpgrade: return 2;
            case WorldMapIconType.EnergyUpgrade: return 3;
            case WorldMapIconType.AbilityPoint: return 4;
            case WorldMapIconType.Keystone: return 5;
            case WorldMapIconType.Mapstone: return 6;
            case WorldMapIconType.MapstonePickup: return 7;
            case WorldMapIconType.KeystoneDoorTwo:
            case WorldMapIconType.KeystoneDoorFour:
            case WorldMapIconType.KeystoneDoorOpen:
            case WorldMapIconType.EnergyGateTwo:
            case WorldMapIconType.EnergyGateFour:
            case WorldMapIconType.EnergyGateSix:
            case WorldMapIconType.EnergyGateEight:
            case WorldMapIconType.EnergyGateTen:
            case WorldMapIconType.EnergyGateTwelve:
            case WorldMapIconType.EnergyGateOpen: return 8;
            case WorldMapIconType.BreakableWall:
            case WorldMapIconType.BreakableWallBroken: return 9;
            case WorldMapIconType.StompableFloor:
            case WorldMapIconType.StompableFloorBroken: return 10;
            default: return 11;
        }
    }

    static bool EnsureJni()
    {
        if (s_jniTried) return s_jniOk;
        s_jniTried = true;
        try
        {
            IntPtr local = AndroidJNI.FindClass(BridgeClass);
            if (local == IntPtr.Zero) { AndroidJNI.ExceptionClear(); return false; }
            s_class = AndroidJNI.NewGlobalRef(local);
            AndroidJNI.DeleteLocalRef(local);
            s_geom = AndroidJNI.GetStaticMethodID(s_class, "setMapGeometry", GeomSig);
            s_dyn = AndroidJNI.GetStaticMethodID(s_class, "setDynamicSnapshot", DynSig);
            s_clear = AndroidJNI.GetStaticMethodID(s_class, "clearGameplay", "()V");
            s_jniOk = s_geom != IntPtr.Zero && s_dyn != IntPtr.Zero;
            if (!s_jniOk) AndroidJNI.ExceptionClear();
        }
        catch (Exception e)
        {
            if (!s_loggedFail) { s_loggedFail = true; Debug.LogWarning("[OriPort] Thor JNI: " + e.Message); }
            s_jniOk = false;
        }
        return s_jniOk;
    }

    static void TryClear()
    {
        try
        {
            if (!EnsureJni() || s_clear == IntPtr.Zero) return;
            AndroidJNI.CallStaticVoidMethod(s_class, s_clear, new jvalue[0]);
        }
        catch { }
    }

    static void CallGeom(string[] ids, string[] names, int[] faceCounts, int[] faceIds, int[] vertCounts, float[] xy)
    {
        var args = new jvalue[6];
        args[0].l = AndroidJNIHelper.ConvertToJNIArray(ids);
        args[1].l = AndroidJNIHelper.ConvertToJNIArray(names);
        args[2].l = AndroidJNIHelper.ConvertToJNIArray(faceCounts);
        args[3].l = AndroidJNIHelper.ConvertToJNIArray(faceIds);
        args[4].l = AndroidJNIHelper.ConvertToJNIArray(vertCounts);
        args[5].l = AndroidJNIHelper.ConvertToJNIArray(xy);
        AndroidJNI.CallStaticVoidMethod(s_class, s_geom, args);
        for (int i = 0; i < 6; i++) if (args[i].l != IntPtr.Zero) AndroidJNI.DeleteLocalRef(args[i].l);
    }

    static void CallDyn(bool gameplayActive, float health, float maxHealth, float energy, float maxEnergy,
                        int level, int experience, int experienceForNextLevel, int skillPoints,
                        int keystones, int mapStones, int completionPercent, int deaths, float playTimeSeconds,
                        int difficulty, int currentAreaIndex, string currentAreaName,
                        float oriX, float oriY, bool faceLeft, bool oriActive,
                        float soulX, float soulY, bool soulActive, long abilities,
                        byte[] faceStates, float[] iconXY, int[] iconKinds, byte[] iconFlags)
    {
        var args = new jvalue[29];
        args[0].z = gameplayActive;
        args[1].f = health; args[2].f = maxHealth; args[3].f = energy; args[4].f = maxEnergy;
        args[5].i = level; args[6].i = experience; args[7].i = experienceForNextLevel; args[8].i = skillPoints;
        args[9].i = keystones; args[10].i = mapStones; args[11].i = completionPercent; args[12].i = deaths;
        args[13].f = playTimeSeconds;
        args[14].i = difficulty; args[15].i = currentAreaIndex;
        args[16].l = AndroidJNI.NewStringUTF(currentAreaName ?? "");
        args[17].f = oriX; args[18].f = oriY;
        args[19].z = faceLeft; args[20].z = oriActive;
        args[21].f = soulX; args[22].f = soulY; args[23].z = soulActive;
        args[24].j = abilities;
        args[25].l = AndroidJNIHelper.ConvertToJNIArray(faceStates ?? new byte[0]);
        args[26].l = AndroidJNIHelper.ConvertToJNIArray(iconXY ?? new float[0]);
        args[27].l = AndroidJNIHelper.ConvertToJNIArray(iconKinds ?? new int[0]);
        args[28].l = AndroidJNIHelper.ConvertToJNIArray(iconFlags ?? new byte[0]);
        AndroidJNI.CallStaticVoidMethod(s_class, s_dyn, args);
        if (args[16].l != IntPtr.Zero) AndroidJNI.DeleteLocalRef(args[16].l);
        for (int i = 25; i <= 28; i++) if (args[i].l != IntPtr.Zero) AndroidJNI.DeleteLocalRef(args[i].l);
    }
}
