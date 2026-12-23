# Wayline Arrows v4.0

**Website:** [marqqo.github.io/Wayline](https://marqqo.github.io/Wayline/) · **39 Obstacles Guide:** [Obstacles Codex](https://marqqo.github.io/Wayline/obstacles.html) · **Privacy Policy:** [Privacy](https://marqqo.github.io/Wayline/privacy.html) · **Download:** [v4.0.0 APK Release](https://github.com/MARQQO/Wayline/releases/tag/v4.0.0)

**Wayline Arrows** is a minimalist architectural arrow-escape puzzle game for Android built with **Kotlin + Jetpack Compose** and a **native C++20 NDK simulation & swarm-generation engine**.

## What's New in v4.0
- **1,000 Sculpted Swarm Levels** (upgraded from 500) across 5 progression tiers:
  - **Lv 1–50 · Mastery**: Introduces and unlocks all **39 distinct obstacles**.
  - **Lv 51–200 · Swarm**: 14×14 → 18×18 multi-obstacle combos.
  - **Lv 201–500 · Labyrinth**: 17×17 → 22×22 deep sinuous ribbons.
  - **Lv 501–750 · Grand C++**: 20×20 → 26×26 native C++20 swarm tier.
  - **Lv 751–1000 · Apex C++**: 23×23 → 30×30 ultra-dense mandala & dragon-coil swarms.
- **Native C++20 Engine (`app/src/main/cpp/`)** built via Android NDK 26.1 & CMake 3.22.1:
  - Fast flat-grid raycasting, cycle detection, state mutations, smart hints, and solvability verification (`libwayline_native.so` via JNI).
  - Live runtime C++20 swarm generator (**"C++ Swarm"** button in Menu & Level Select) for endless ultra-hard boards.
- **48 Architectural Silhouettes & 6 Flow-Field Weavers** (`concentric`, `spiral`, `mirror_bi`, `quad_sym`, `braid`, `serpentine`) weaving long sinuous arrow ribbons into sculpted art.
- **39 Distinct Obstacles Across 6 Families** (ALL unlock between Level 1 and Level 48!):
  - **Mirrors & Optics (8):** `/`, `\`, Flip Mirror (`MD`), CW Vane (`VN`), CCW Vane (`VW`), One-Way Mirror (`PM`), Side-Step Lens (`SL`), Spin Mirror (`CM`).
  - **Holes, Portals & Warps (7):** Void Hole (`P`), Cyan Wormhole (`WH`), Sealing Sink (`SP`), Gravity Sink (`BH`), Amber Wormhole (`WB`), Mirror Rift (`RW`), Awakening Vortex (`VS`).
  - **Gates & Breakables (9):** Obsidian Block (`ST`), Brittle Pane (`CG`), Frost Block (`IC`), Seal 2 (`CR`), Heavy Seal 4 (`DL`), One-Way Gates (`OG`, `OL`, `OU`, `OD`).
  - **Switches & Locks (6):** Toggle Switch (`SW`), Phase Gates (`BG`, `BR`), Golden Key (`KY`), Vault Lock (`LK`), Pulse Gate (`TM`).
  - **Conveyors & Dials (5):** Conveyors (`FR`, `FL`, `FU`, `FD`), Rotating Turntable (`TR`).
  - **Energy & Special (4):** Shock Charge (`BM`), Magnet Sink (`MG`), Ghost Veil (`SZ`), Hyper Bridge (`FX`).
- **Upgraded Feel & Visuals**:
  - Staggered radial swarm ripple entrance, kinetic neighbor recoil, beveled sculpted arrow ribbons, wormhole teleport split animations, wake trails, and obstacle-specific particle bursts.
  - Tap any obstacle to inspect its rule, **Obstacle Codex** (`39/39`), **Undo** button, combo streak badge & harmonic chimes, and zoom `80%–300%` with segment-distance hit testing.

## Building & Testing

### C++20 Native Engine Tests & Level Generator
```bash
g++ -std=c++20 -O3 app/src/main/cpp/wayline_engine.cpp \
  app/src/main/cpp/wayline_generator.cpp \
  app/src/main/cpp/wayline_cli.cpp -o /tmp/wayline_cli
/tmp/wayline_cli --test
```

### Android Unit Tests & Debug APK
```bash
gradle testDebugUnitTest assembleDebug
```
Requires Android SDK, NDK `26.1.10909125`, and CMake `3.22.1`.
