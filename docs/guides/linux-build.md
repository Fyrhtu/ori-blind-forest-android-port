# Linux build (Arch / Omarchy)

Build a debug-signed APK from this repository on Linux. The Unity project, patched game DLLs, AssetRipper export and converter kit stay **outside git**. Nothing in this guide commits game files.

The fork's default Android applicationId is `com.oriport.ori.thor`, so a debug-signed build installs beside the official `com.oriport.ori` app. Override with `ORIPORT_APP_ID` if needed.

## Packages

On Arch / Omarchy:

```bash
sudo pacman -S --needed git unzip python base-devel
```

Install the **.NET 8 SDK** (`dotnet` on `PATH`). Unity's Android player build also needs a JDK; Unity's Android Build Support module ships one.

## Unity 2022.3.62f3

1. Install Unity Hub, sign in, and activate a Personal licence.
2. Install editor **2022.3.62f3** with **Android Build Support**, including OpenJDK, SDK and NDK.

Default editor path:

```text
~/Unity/Hub/Editor/2022.3.62f3/Editor/Unity
```

Override with `UNITY_EDITOR` if the editor lives elsewhere. The phone converter uses the NDK bundled at `Editor/Data/PlaybackEngines/AndroidPlayer/NDK`.

HybridCLR **v9.1.0** is pulled by the Unity project (`Packages/manifest.json` → `https://github.com/focus-creative-games/hybridclr_unity.git#v9.1.0`). `git` must be on `PATH`. The first editor launch needs the network.

## Steam game DLL

This port is pinned to the Steam build of *Ori and the Blind Forest: Definitive Edition*. Check the game DLL before patching:

```bash
sha256sum "/path/to/Ori DE/oriDE_Data/Managed/Assembly-CSharp.dll"
```

Expected:

```text
18e70a4c96f093b6dc0ece83ad2842fd45a130196f17a13008d202e7b69c1d88
```

`release/apk.sh` repeats the check when `STEAM_ASSEMBLY_CSHARP` points at that file.

## AssetRipper settings assets

Export the Steam `oriDE_Data` folder with AssetRipper 2.0.0 (Linux build from the GitHub releases). `sync-game-settings.sh` copies four files from the export:

- `ProjectSettings/TagManager.asset`
- `ProjectSettings/TimeManager.asset`
- `ProjectSettings/DynamicsManager.asset`
- `ProjectSettings/AudioManager.asset`

Point `ORI_EXTRACTED` at the exported Unity project (the folder that contains `ProjectSettings/` and `Assets/`).

## Patched game DLLs

HybridCLR reads the IL-patched game assemblies at **app build time** (method bridges and `link.xml`). They are not committed.

```bash
dotnet build -c Release converter/Spike
```

Patch each of these Steam `Managed/` DLLs with the converter's `ilpatch` command (see `converter/README.md`) into one folder, and set `PATCHED_DLLS` to that folder:

`LibTessDotNet`, `LostPolygon.SpriteSharp.Clipper`, `J2i.Net.XInputWrapper`, `SteamworksManaged`, `Assembly-CSharp-firstpass`, `Assembly-CSharp`.

`build-glue.sh` writes `OriPort.Glue.dll` into the same folder.

## Kit from the official APK

The on-device converter needs `assets/kit/` from the official **v1.0.2** APK (`classdata.tpk`, `template`, `templatescene`, `compat-layouts/`, `levels.txt`, `shared.txt`). Do not commit the kit.

## Bootstrap and APK

From the repository root:

```bash
export UNITY_PROJECT="${XDG_DATA_HOME:-$HOME/.local/share}/oriport-thor/unity"
export PATCHED_DLLS="${XDG_DATA_HOME:-$HOME/.local/share}/oriport-thor/patched-dlls"
export ORI_EXTRACTED="${XDG_DATA_HOME:-$HOME/.local/share}/oriport-thor/extracted"
export KIT="$PWD/assets/kit"
export ORIPORT_APP_ID="com.oriport.ori.thor"

release/bootstrap-project.sh /path/to/Ori-BF-Port-1.0.2.apk
release/apk.sh
```

`bootstrap-project.sh` creates or verifies the Unity project, writes the HybridCLR package reference, and extracts `assets/kit/` from the APK you pass. `apk.sh` builds the phone converter, compiles the glue DLL, syncs sources and settings, runs `HclrBuild.Install` when `HybridCLRData/` is missing, then Unity batchmode `HclrBuild.BuildGameTest`.

Useful flags and overrides:

| Name | Role |
| --- | --- |
| `--skip-converter` | Reuse an already built `converter/Phone/.../oriport-converter` |
| `UNITY_EDITOR` | Editor binary |
| `UNITY_PROJECT` | Local Unity project (must be outside this clone) |
| `PATCHED_DLLS` | IL-patched game DLLs |
| `ORI_EXTRACTED` | AssetRipper export |
| `KIT` | Converter kit folder |
| `ORIPORT_APP_ID` | Android applicationId |
| `ORIPORT_KEYS` | Optional folder with `oriport.keystore` and `password.txt`; omit for Unity's debug key |

The APK is written to `$UNITY_PROJECT/Builds/OriPort.apk`. `release/release.sh <version>` calls this in-repo `apk.sh`.

Without `ORIPORT_KEYS`, Unity signs with the debug key. Combined with `com.oriport.ori.thor`, that APK installs side-by-side with the official app.
