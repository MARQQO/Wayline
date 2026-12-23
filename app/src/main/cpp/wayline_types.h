#pragma once

#include <cstdint>
#include <string>
#include <vector>

namespace wayline {

// Matches Kotlin Direction.ordinal: R=0, L=1, D=2, U=3
enum class Dir : int {
    RIGHT = 0,
    LEFT = 1,
    DOWN = 2,
    UP = 3
};

inline int dirDx(Dir d) {
    switch (d) {
        case Dir::RIGHT: return 1;
        case Dir::LEFT: return -1;
        case Dir::DOWN: return 0;
        case Dir::UP: return 0;
    }
    return 0;
}

inline int dirDy(Dir d) {
    switch (d) {
        case Dir::RIGHT: return 0;
        case Dir::LEFT: return 0;
        case Dir::DOWN: return 1;
        case Dir::UP: return -1;
    }
    return 0;
}

inline char dirChar(Dir d) {
    switch (d) {
        case Dir::RIGHT: return 'R';
        case Dir::LEFT: return 'L';
        case Dir::DOWN: return 'D';
        case Dir::UP: return 'U';
    }
    return 'R';
}

inline Dir charToDir(char c) {
    switch (c) {
        case 'R': return Dir::RIGHT;
        case 'L': return Dir::LEFT;
        case 'D': return Dir::DOWN;
        case 'U': return Dir::UP;
    }
    return Dir::RIGHT;
}

inline Dir rotCW(Dir d) {
    switch (d) {
        case Dir::RIGHT: return Dir::DOWN;
        case Dir::DOWN: return Dir::LEFT;
        case Dir::LEFT: return Dir::UP;
        case Dir::UP: return Dir::RIGHT;
    }
    return d;
}

inline Dir rotCCW(Dir d) {
    switch (d) {
        case Dir::RIGHT: return Dir::UP;
        case Dir::UP: return Dir::LEFT;
        case Dir::LEFT: return Dir::DOWN;
        case Dir::DOWN: return Dir::RIGHT;
    }
    return d;
}

inline Dir reverseDir(Dir d) {
    switch (d) {
        case Dir::RIGHT: return Dir::LEFT;
        case Dir::LEFT: return Dir::RIGHT;
        case Dir::DOWN: return Dir::UP;
        case Dir::UP: return Dir::DOWN;
    }
    return d;
}

inline Dir reflectSlash(Dir d) {
    switch (d) {
        case Dir::RIGHT: return Dir::UP;
        case Dir::UP: return Dir::RIGHT;
        case Dir::LEFT: return Dir::DOWN;
        case Dir::DOWN: return Dir::LEFT;
    }
    return d;
}

inline Dir reflectBackslash(Dir d) {
    switch (d) {
        case Dir::RIGHT: return Dir::DOWN;
        case Dir::DOWN: return Dir::RIGHT;
        case Dir::LEFT: return Dir::UP;
        case Dir::UP: return Dir::LEFT;
    }
    return d;
}

// Clockwise index mapping for Turntable (TR): 0=R, 1=D, 2=L, 3=U
inline Dir cwIndexToDir(int idx) {
    switch (((idx % 4) + 4) % 4) {
        case 0: return Dir::RIGHT;
        case 1: return Dir::DOWN;
        case 2: return Dir::LEFT;
        default: return Dir::UP;
    }
}

struct Cell {
    int x = 0;
    int y = 0;
};

struct Waypoint {
    float x = 0.0f;
    float y = 0.0f;
    // 0=normal, 1=warp_in, 2=warp_out, 3=jump_start, 4=jump_end
    int kind = 0;
};

struct Arrow {
    int id = 0;
    std::vector<Cell> cells;
    Dir dir = Dir::RIGHT;

    int headX() const { return cells.back().x; }
    int headY() const { return cells.back().y; }
};

struct Obstacle {
    int x = 0;
    int y = 0;
    std::string type;
    int pair = 0;
    int state = 0;
};

struct BoardState {
    int cols = 0;
    int rows = 0;
    std::vector<Arrow> arrows;
    std::vector<Obstacle> obs;
    int moveCount = 0;
    bool phaseFlipped = false;
    int keysCollected = 0;
};

struct TouchedObstacle {
    int x = 0;
    int y = 0;
    std::string type;
};

struct RayEvent {
    int x = 0;
    int y = 0;
    std::string tag; // mirror, portal, blackhole, seal_sink, warp, shatter, switch, key, bomb, magnet, phase, jump, conveyor
};

struct RayResult {
    bool isClear = false;
    int blockerArrowId = -1; // -1 means wall/obstacle/loop or none
    int hitCellX = -1;
    int hitCellY = -1;
    bool blockedByObstacle = false;
    Dir exitDir = Dir::RIGHT;
    bool absorbedByPortal = false;
    bool hasPortalCell = false;
    float portalX = 0.0f;
    float portalY = 0.0f;
    std::vector<Waypoint> waypoints;
    std::vector<TouchedObstacle> touched;
    std::vector<RayEvent> events;
};

struct LevelSpec {
    int id = 1;
    int cols = 8;
    int rows = 8;
    std::string shape = "rect";
    std::string title;
    std::string tier; // "mastery", "swarm", "labyrinth", "grand", "apex"
    std::string engineMode; // "cpp" for harder levels / generated, "hybrid" for 1-500
    int depth = 1;
    bool milestone = false;
    bool nativeHard = false;
    std::vector<std::string> unlocks; // obstacle codes introduced on this level (Lv 1-50)
    std::vector<Arrow> arrows;
    std::vector<Obstacle> obs;
};

struct ObstacleMeta {
    const char* code;
    const char* name;
    int unlockLevel;
};

inline const std::vector<ObstacleMeta>& allObstaclesCatalog() {
    static const std::vector<ObstacleMeta> kCatalog = {
        {"/",  "Prism Mirror /",    1},
        {"\\", "Prism Mirror \\",   2},
        {"P",  "Void Hole",         2},
        {"ST", "Obsidian Block",    3},
        {"MD", "Flip Mirror",       4},
        {"VN", "CW Vane",           5},
        {"VW", "CCW Vane",          6},
        {"WH", "Cyan Wormhole",     7},
        {"PM", "One-Way Mirror",    8},
        {"OG", "Gate East",         9},
        {"SL", "Side-Step Lens",   10},
        {"SP", "Sealing Sink",     11},
        {"CM", "Spin Mirror",      12},
        {"CG", "Brittle Pane",     13},
        {"BH", "Gravity Sink",     14},
        {"IC", "Frost Block",      15},
        {"WB", "Amber Wormhole",   16},
        {"RW", "Mirror Rift",      18},
        {"CR", "Seal (2)",         19},
        {"VS", "Awakening Vortex", 20},
        {"SW", "Toggle Switch",    21},
        {"BG", "Phase Gate Open",  22},
        {"DL", "Heavy Seal (4)",   23},
        {"BR", "Phase Gate Shut",  24},
        {"OL", "Gate West",        25},
        {"KY", "Golden Key",       26},
        {"OU", "Gate North",       27},
        {"LK", "Vault Lock",       28},
        {"OD", "Gate South",       29},
        {"TM", "Pulse Gate",       30},
        {"FR", "Conveyor East",    32},
        {"FL", "Conveyor West",    34},
        {"FU", "Conveyor North",   36},
        {"FD", "Conveyor South",   38},
        {"TR", "Turntable",        40},
        {"BM", "Shock Charge",     42},
        {"MG", "Magnet Sink",      44},
        {"SZ", "Ghost Veil",       46},
        {"FX", "Hyper Bridge",     48}
    };
    return kCatalog;
}

} // namespace wayline
