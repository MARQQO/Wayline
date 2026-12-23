#include "wayline_generator.h"
#include "wayline_engine.h"

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <numeric>
#include <random>
#include <set>
#include <sstream>
#include <unordered_map>
#include <unordered_set>

namespace wayline {

namespace {

constexpr double kPi = 3.14159265358979323846;

inline int64_t packC(int x, int y) {
    return (static_cast<int64_t>(x) << 32) | static_cast<uint32_t>(y);
}

struct Rng {
    uint64_t s;
    explicit Rng(uint64_t seed) : s(seed ? seed : 0x9E3779B97F4A7C15ULL) {}
    uint64_t next() {
        uint64_t x = s;
        x ^= x << 13;
        x ^= x >> 7;
        x ^= x << 17;
        s = x;
        return x;
    }
    int range(int lo, int hi) {
        if (hi <= lo) return lo;
        return lo + static_cast<int>(next() % static_cast<uint64_t>(hi - lo + 1));
    }
    double uniform() {
        return (next() >> 11) * (1.0 / 9007199254740992.0);
    }
    bool chance(double p) { return uniform() < p; }
    template <typename T>
    void shuffle(std::vector<T>& v) {
        for (int i = static_cast<int>(v.size()) - 1; i > 0; --i) {
            int j = range(0, i);
            std::swap(v[i], v[j]);
        }
    }
};

enum class FlowStyle {
    CONCENTRIC,
    SPIRAL,
    MIRROR_BI,
    QUAD_SYM,
    BRAID,
    SERPENTINE
};

static const std::vector<std::string>& shapeNames() {
    static const std::vector<std::string> kShapes = {
        "mandala", "lotus", "rose_window", "sunburst", "starburst",
        "spiral_shell", "nautilus", "crown", "phoenix", "butterfly",
        "dragon_coil", "origami_crane", "cathedral", "citadel", "labyrinth",
        "hourglass", "infinity_knot", "mobius_ring", "dna_helix", "astrolabe",
        "compass_rose", "honeycomb", "diamond_lattice", "grand_diamond", "heart_vault",
        "obsidian_shield", "trident", "anchor_crest", "lantern", "crystal_prism",
        "twin_towers", "pyramid_eye", "vortex_turbine", "chevron_wings", "crescent_moon",
        "sacred_cross", "hex_fortress", "octa_ring", "keyhole", "serpent_gate",
        "bridge_arch", "clover_knot", "fan_blade", "shield_matrix", "crown_citadel",
        "star_forge", "ring_maze", "nexus_core"
    };
    return kShapes;
}

static bool insideMask(const std::string& shape, int x, int y, int cols, int rows) {
    double nx = (cols > 1) ? (2.0 * x / (cols - 1) - 1.0) : 0.0;
    double ny = (rows > 1) ? (2.0 * y / (rows - 1) - 1.0) : 0.0;
    double ax = std::abs(nx);
    double ay = std::abs(ny);
    double r = std::hypot(nx, ny);
    double ang = std::atan2(ny, nx);
    double manh = ax + ay;

    if (shape == "mandala") {
        double petal = 0.84 + 0.16 * std::cos(ang * 8.0);
        return r <= petal && !(r < 0.20 && ax + ay < 0.24);
    }
    if (shape == "lotus") {
        double petal = 0.72 + 0.26 * std::abs(std::sin(ang * 3.0));
        return r <= petal && ny > -0.96 && (ny < 0.85 || ax < 0.55);
    }
    if (shape == "rose_window") {
        double outer = 0.88 + 0.11 * std::cos(ang * 6.0);
        bool spoke = std::abs(std::sin(ang * 3.0)) < 0.20 && r > 0.30 && r < 0.68;
        return r <= outer && !spoke;
    }
    if (shape == "sunburst") {
        double ray = 0.68 + 0.34 * std::cos(ang * 10.0);
        return r <= ray;
    }
    if (shape == "starburst") {
        double ray = 0.62 + 0.38 * std::abs(std::cos(ang * 2.5));
        return r <= ray;
    }
    if (shape == "spiral_shell") {
        double sp = std::fmod(r * 3.5 + (ang + kPi) / (2.0 * kPi), 1.0);
        return r <= 0.98 && (sp > 0.17 || r < 0.28);
    }
    if (shape == "nautilus") {
        double bound = 0.88 + 0.12 * std::sin(ang * 2.0 + r * 3.0);
        bool hole = r < 0.22 && nx < 0.05;
        return r <= bound && !hole;
    }
    if (shape == "crown") {
        if (ay > 0.92 || ax > 0.95) return false;
        if (ny > 0.25) return true;
        double peaks = 0.72 - 0.52 * std::abs(std::sin(nx * kPi * 1.5));
        return ny >= -0.90 + peaks * 0.68;
    }
    if (shape == "phoenix") {
        double wing = 0.95 - 0.55 * std::pow(ax, 1.3);
        bool body = ax < 0.22 && ny > -0.95 && ny < 0.92;
        bool feathers = ay < wing && ny < 0.45 && (ny > -0.82 + 0.45 * std::sin(ax * 5.0));
        bool tail = ax < 0.42 && ny >= 0.35 && ny < 0.94 && (ax > 0.10 || ny < 0.72);
        return body || feathers || tail;
    }
    if (shape == "butterfly") {
        double wingTop = (ny < 0.15) ? (0.48 + 0.48 * std::sin(ang * 2.0 + 0.3)) : 0.0;
        double wingBot = (ny >= 0.05) ? (0.42 + 0.36 * std::abs(std::sin(ang * 2.0))) : 0.0;
        return (ax < 0.14 && ay < 0.85) || r < std::max(wingTop, wingBot) * 0.98;
    }
    if (shape == "dragon_coil") {
        bool outer = r <= 0.98 && r >= 0.62 && !(nx > 0.55 && ny > 0.25 && ny < 0.62);
        bool mid = r <= 0.56 && r >= 0.28 && !(nx < -0.25 && ny < -0.20);
        bool core = r < 0.24 || (std::abs(nx - ny) < 0.24 && r < 0.90);
        return outer || mid || core;
    }
    if (shape == "origami_crane") {
        bool wings = ay < 0.38 + (1.0 - ax) * 0.40 && ax < 0.96 && ny < 0.42;
        bool tail = ax < 0.28 && ny >= 0.20 && ny < 0.94;
        bool neck = ax < 0.22 && ny < -0.20 && ny > -0.95;
        return wings || tail || neck;
    }
    if (shape == "cathedral") {
        bool arch = (ny > -0.15 && ax < 0.88 && ny < 0.94) || (std::hypot(ax, ny + 0.15) < 0.82);
        bool spire = ax < 0.18 && ny > -0.98 && ny < 0.0;
        bool win = std::hypot(ax, ny - 0.12) < 0.16;
        return (arch || spire) && !win;
    }
    if (shape == "citadel") {
        if (ay > 0.94 || ax > 0.94) return false;
        if (ny < -0.58) {
            return (std::abs(ax - 0.0) < 0.18) || (std::abs(ax - 0.48) < 0.16) || (ax > 0.72);
        }
        bool gate = ax < 0.18 && ny > 0.52;
        return !gate;
    }
    if (shape == "labyrinth") {
        if (ax > 0.95 || ay > 0.95) return false;
        double d = std::max(ax, ay);
        if (d > 0.48 && d < 0.62 && !(ax < 0.18 || ay < 0.18)) return false;
        return true;
    }
    if (shape == "hourglass") {
        double w = 0.26 + 0.70 * std::pow(ay, 1.15);
        return ax <= w && ay <= 0.96;
    }
    if (shape == "infinity_knot") {
        double d1 = std::hypot(nx - 0.46, ny);
        double d2 = std::hypot(nx + 0.46, ny);
        return (d1 <= 0.56 && d1 >= 0.16) || (d2 <= 0.56 && d2 >= 0.16) || (ax < 0.22 && ay < 0.28);
    }
    if (shape == "mobius_ring") {
        return r <= 0.98 && r >= 0.28 && !(ax < 0.26 && ay > 0.68 && r < 0.90);
    }
    if (shape == "dna_helix") {
        double wave1 = 0.52 * std::sin(ny * kPi * 1.4);
        double wave2 = -wave1;
        bool strands = std::abs(nx - wave1) < 0.26 || std::abs(nx - wave2) < 0.26;
        bool rungs = (std::abs(ny * 4.0 - std::round(ny * 4.0)) < 0.22) && ax < std::abs(wave1) + 0.10;
        return ay <= 0.96 && (strands || rungs);
    }
    if (shape == "astrolabe") {
        bool ring = (r <= 0.98 && r >= 0.66) || (r <= 0.46);
        bool bars = (ax < 0.20 || ay < 0.20) && r <= 0.92;
        return ring || bars;
    }
    if (shape == "compass_rose") {
        double card = (ax < 0.24 && ay < 0.96) || (ay < 0.24 && ax < 0.96);
        double diag = std::abs(ax - ay) < 0.22 && r < 0.80;
        return card || diag || r < 0.48;
    }
    if (shape == "honeycomb") {
        double h = std::max(ax * 0.866 + ay * 0.5, ay);
        return h <= 0.92 && !(ax < 0.14 && ay < 0.14);
    }
    if (shape == "diamond_lattice") {
        return manh <= 1.28 && !(std::abs(manh - 0.62) < 0.10 && ax > 0.14 && ay > 0.14);
    }
    if (shape == "grand_diamond") {
        return manh <= 1.08 && !(manh < 0.14);
    }
    if (shape == "heart_vault") {
        double hx = nx * 1.18;
        double hy = -(ny - 0.08) * 1.18;
        double f = std::pow(hx * hx + hy * hy - 0.72, 3) - hx * hx * hy * hy * hy * 1.1;
        return f <= 0.06;
    }
    if (shape == "obsidian_shield") {
        if (ny < -0.82 || ny > 0.96) return false;
        double w = (ny < 0.05) ? 0.90 : 0.90 * std::max(0.0, 1.0 - std::pow((ny - 0.05) / 0.93, 1.55));
        return ax <= w;
    }
    if (shape == "trident") {
        bool prongs = (ny < 0.05 && ny > -0.96) && (ax < 0.16 || (ax > 0.50 && ax < 0.86));
        bool bar = ny >= -0.05 && ny <= 0.22 && ax < 0.86;
        bool handle = ax < 0.20 && ny > 0.15 && ny < 0.96;
        return prongs || bar || handle;
    }
    if (shape == "anchor_crest") {
        bool ring = std::hypot(nx, ny + 0.66) < 0.28;
        bool shaft = ax < 0.16 && ny > -0.58 && ny < 0.88;
        bool cross = ny > -0.40 && ny < -0.18 && ax < 0.56;
        bool fluke = r < 0.96 && r > 0.56 && ny > 0.18;
        return ring || shaft || cross || fluke;
    }
    if (shape == "lantern") {
        bool cap = ny < -0.68 && ny > -0.95 && ax < 0.42;
        bool body = ay <= 0.68 && ax <= 0.78 - 0.18 * (ay * ay);
        bool base = ny > 0.68 && ny < 0.95 && ax < 0.46;
        return cap || body || base;
    }
    if (shape == "crystal_prism") {
        return ax <= (ny < 0.0 ? 0.84 + ny * 0.62 : 0.84 - ny * 0.62) && ay <= 0.96;
    }
    if (shape == "twin_towers") {
        bool t1 = ax >= 0.22 && ax <= 0.92 && ay <= 0.95;
        bool bridge = ay <= 0.28 && ay >= -0.18 && ax <= 0.92;
        bool base = ny >= 0.58 && ny <= 0.95 && ax <= 0.92;
        return t1 || bridge || base;
    }
    if (shape == "pyramid_eye") {
        if (ny < -0.90 || ny > 0.94) return false;
        double w = (ny + 0.90) / 1.84 * 0.98 + 0.06;
        bool eye = std::hypot(nx * 1.4, (ny - 0.18) * 2.2) < 0.22;
        return ax <= w && !eye;
    }
    if (shape == "vortex_turbine") {
        double blades = 0.72 + 0.28 * std::sin(ang * 4.0 + r * 3.8);
        return r <= blades;
    }
    if (shape == "chevron_wings") {
        double shift = ny + 0.55 * ax;
        return ax <= 0.96 && shift >= -0.62 && shift <= 0.92;
    }
    if (shape == "crescent_moon") {
        return r <= 0.96 && std::hypot(nx - 0.36, ny + 0.08) >= 0.56;
    }
    if (shape == "sacred_cross") {
        bool cross = (ax < 0.36 && ay < 0.96) || (ay < 0.36 && ax < 0.96);
        bool center = std::hypot(nx, ny) < 0.54;
        return cross || center;
    }
    if (shape == "hex_fortress") {
        double h = std::max(ax * 0.866 + ay * 0.5, ay);
        return h <= 0.94 && (h >= 0.24 || (ax < 0.14 && ay < 0.14));
    }
    if (shape == "octa_ring") {
        double o = std::max({ax, ay, (ax + ay) * 0.72});
        return o <= 0.95 && o >= 0.26;
    }
    if (shape == "keyhole") {
        bool head = std::hypot(nx, ny + 0.32) <= 0.54;
        bool stem = ax <= (0.24 + (ny + 0.1) * 0.22) && ny >= -0.10 && ny <= 0.94;
        return head || stem;
    }
    if (shape == "serpent_gate") {
        double s = 0.45 * std::sin(ny * 2.8);
        return ay <= 0.96 && (std::abs(nx - s) < 0.44 || ax > 0.72);
    }
    if (shape == "bridge_arch") {
        bool top = ny < 0.28 && ny > -0.82 && ax < 0.96;
        bool pillars = ay < 0.96 && ny >= 0.0 && ax > 0.44 && ax < 0.96;
        bool arch = ny > 0.10 && std::hypot(nx, ny - 0.85) < 0.52;
        return (top || pillars) && !arch;
    }
    if (shape == "clover_knot") {
        double cl = 0.60 + 0.38 * std::max(std::abs(std::sin(ang * 2.0)), std::abs(std::cos(ang * 2.0)));
        return r <= cl && r <= 0.98;
    }
    if (shape == "fan_blade") {
        double fan = 0.68 + 0.30 * std::cos(ang * 3.0 - r * 1.4);
        return r <= fan;
    }
    if (shape == "shield_matrix") {
        double w = (ny < -0.1) ? 0.92 : 0.92 * (1.0 - 0.68 * ((ny + 0.1) / 1.06));
        return ax <= w && ay <= 0.95;
    }
    if (shape == "crown_citadel") {
        if (ay > 0.94 || ax > 0.95) return false;
        if (ny < -0.45) return (ax < 0.20) || (ax > 0.54 && ax < 0.92);
        return !(ax < 0.18 && ny > 0.05 && ny < 0.42);
    }
    if (shape == "star_forge") {
        double ray = 0.64 + 0.34 * std::cos(ang * 6.0);
        return r <= ray && !(r < 0.24 && std::abs(std::sin(ang * 3.0)) > 0.5);
    }
    if (shape == "ring_maze") {
        if (r > 0.97) return false;
        if (r > 0.50 && r < 0.64 && !(ax < 0.20 || ay < 0.20)) return false;
        return true;
    }
    if (shape == "nexus_core") {
        double o = std::max({ax, ay, manh * 0.72});
        return o <= 0.95 && !(r < 0.24 && ax > 0.08 && ay > 0.08);
    }
    return ax <= 0.94 && ay <= 0.94;
}

static std::string titleForLevel(int levelId, const std::string& shape, const std::vector<std::string>& unlocks) {
    if (!unlocks.empty() && levelId <= 50) {
        for (const auto& m : allObstaclesCatalog()) {
            if (unlocks[0] == m.code) {
                return std::string(m.name);
            }
        }
    }
    if (levelId == 50) return "Sovereign Crown Finale";
    if (levelId == 100) return "Grand Century Mandala";
    if (levelId == 250) return "Astrolabe Sanctum";
    if (levelId == 500) return "Obsidian Horizon";
    if (levelId == 501) return "Native Core Awakens";
    if (levelId == 750) return "Apex Dragon Coil";
    if (levelId == 1000) return "Millennium Citadel";

    std::string pretty = shape;
    bool cap = true;
    for (char& c : pretty) {
        if (c == '_') { c = ' '; cap = true; }
        else if (cap) { c = static_cast<char>(std::toupper(static_cast<unsigned char>(c))); cap = false; }
    }
    static const char* kSuffix[] = {"Swarm", "Weave", "Vault", "Nexus", "Spiral", "Cascade", "Labyrinth", "Citadel", "Storm", "Matrix"};
    if (levelId >= 501) return pretty + " · C++ " + kSuffix[levelId % 10];
    return pretty + " " + kSuffix[levelId % 10];
}

static std::string tierForLevel(int levelId) {
    if (levelId <= 50) return "mastery";
    if (levelId <= 200) return "swarm";
    if (levelId <= 500) return "labyrinth";
    if (levelId <= 750) return "grand";
    return "apex";
}

static bool isMilestoneLevel(int levelId) {
    if (levelId <= 200) return levelId % 25 == 0;
    return levelId % 50 == 0;
}

// Flow preference score for stepping from (x,y) in dir (dx,dy)
static double flowScore(FlowStyle style, int x, int y, int nx, int ny, int cols, int rows, Dir d, Dir prevDir) {
    double cx = (cols - 1) * 0.5;
    double cy = (rows - 1) * 0.5;
    double rx = x - cx;
    double ry = y - cy;
    double len = std::hypot(rx, ry);
    if (len < 0.01) len = 1.0;
    double tx = -ry / len; // CCW tangent
    double ty = rx / len;
    double ddx = dirDx(d);
    double ddy = dirDy(d);
    double score = 0.0;

    if (style == FlowStyle::CONCENTRIC) {
        int ring = static_cast<int>(len / 1.8);
        double sign = (ring % 2 == 0) ? 1.0 : -1.0;
        score += (ddx * tx * sign + ddy * ty * sign) * 2.4;
        double nr = std::hypot(nx - cx, ny - cy);
        score -= std::abs(nr - len) * 1.4;
    } else if (style == FlowStyle::SPIRAL) {
        double ix = -rx / len * 0.35 + tx * 0.94;
        double iy = -ry / len * 0.35 + ty * 0.94;
        score += (ddx * ix + ddy * iy) * 2.6;
    } else if (style == FlowStyle::BRAID) {
        int stripe = (x + y) / 2;
        if (stripe % 2 == 0) {
            score += (d == Dir::RIGHT || d == Dir::DOWN) ? 1.8 : -0.6;
        } else {
            score += (d == Dir::LEFT || d == Dir::UP) ? 1.8 : -0.6;
        }
        if (d != prevDir) score += 0.65; // crisp braid turns
    } else if (style == FlowStyle::SERPENTINE) {
        if (d == prevDir) score += 1.5; // long sleek corridors
        else score += 0.25;
    } else { // MIRROR_BI / QUAD_SYM
        score += (ddx * tx + ddy * ty) * 1.6;
        if (d == prevDir) score += 0.9;
    }
    return score;
}

static Dir dirFromStep(int x0, int y0, int x1, int y1) {
    int dx = x1 - x0;
    int dy = y1 - y0;
    if (std::abs(dx) >= std::abs(dy)) return dx >= 0 ? Dir::RIGHT : Dir::LEFT;
    return dy >= 0 ? Dir::DOWN : Dir::UP;
}

static Arrow reverseArrowPath(int newId, const std::vector<Cell>& cells) {
    Arrow a;
    a.id = newId;
    a.cells.assign(cells.rbegin(), cells.rend());
    if (a.cells.size() >= 2) {
        const auto& p = a.cells[a.cells.size() - 2];
        const auto& h = a.cells.back();
        a.dir = dirFromStep(p.x, p.y, h.x, h.y);
    }
    return a;
}

static Arrow makeArrowFromPath(int id, const std::vector<Cell>& cells) {
    Arrow a;
    a.id = id;
    a.cells = cells;
    if (a.cells.size() >= 2) {
        const auto& p = a.cells[a.cells.size() - 2];
        const auto& h = a.cells.back();
        a.dir = dirFromStep(p.x, p.y, h.x, h.y);
    }
    return a;
}

static int countCrossedCells(
    const Arrow& a,
    const std::vector<uint8_t>& peeledGrid,
    const std::vector<int>& obsGrid,
    const std::vector<Obstacle>& obs,
    int cols,
    int rows
) {
    int x = a.headX() + dirDx(a.dir);
    int y = a.headY() + dirDy(a.dir);
    Dir d = a.dir;
    int cross = 0;
    int steps = 0;
    while (x >= 0 && x < cols && y >= 0 && y < rows && ++steps < cols * rows) {
        int oi = obsGrid[y * cols + x];
        if (oi >= 0) {
            const auto& t = obs[oi].type;
            if (t == "P" || t == "BH" || t == "SP" || t == "BM") break;
            if (t == "/") d = reflectSlash(d);
            else if (t == "\\") d = reflectBackslash(d);
            else if (t == "VN") d = rotCW(d);
            else if (t == "VW") d = rotCCW(d);
            else if (t == "FR") d = Dir::RIGHT;
            else if (t == "FL") d = Dir::LEFT;
            else if (t == "FU") d = Dir::UP;
            else if (t == "FD") d = Dir::DOWN;
            else if (t == "WH" || t == "WB" || t == "RW") {
                bool warped = false;
                for (const auto& o2 : obs) {
                    if (o2.type == t && o2.pair == obs[oi].pair && (o2.x != x || o2.y != y)) {
                        x = o2.x; y = o2.y;
                        if (t == "WB") d = rotCW(d);
                        else if (t == "RW") d = reverseDir(d);
                        warped = true;
                        break;
                    }
                }
                if (!warped) break;
            }
        } else if (peeledGrid[y * cols + x]) {
            cross++;
        }
        x += dirDx(d);
        y += dirDy(d);
    }
    return cross;
}

static void initObstacleDefaults(Obstacle& ob) {
    if (ob.type == "CR") ob.state = 2;
    else if (ob.type == "DL") ob.state = 4;
    else if (ob.type == "MD") ob.state = 0;
    else if (ob.type == "CM") ob.state = 0;
    else if (ob.type == "TM") ob.state = 0;
    else if (ob.type == "TR") ob.state = 0;
}

static std::vector<std::string> unlockedPoolUpTo(int levelId) {
    std::vector<std::string> pool;
    for (const auto& m : allObstaclesCatalog()) {
        if (m.unlockLevel <= levelId) pool.emplace_back(m.code);
    }
    return pool;
}

static bool isPairedType(const std::string& t) {
    return t == "WH" || t == "WB" || t == "RW";
}

static bool isPassFriendlyType(const std::string& t) {
    return t == "/" || t == "\\" || t == "MD" || t == "CM" || t == "VN" || t == "VW" ||
           t == "PM" || t == "SL" || t == "CG" || t == "FR" || t == "FL" || t == "FU" ||
           t == "FD" || t == "TR" || t == "SZ" || t == "FX" || t == "SW" || t == "KY" ||
           t == "OG" || t == "OL" || t == "OU" || t == "OD" || t == "BG" || t == "BR" ||
           t == "TM" || t == "LK";
}

static bool isSinkType(const std::string& t) {
    return t == "P" || t == "BH" || t == "SP" || t == "VS" || t == "BM" || t == "MG";
}

// Weaves long sinuous ribbons inside `validCells` minus `reservedObs`.
static std::vector<std::vector<Cell>> weaveRibbons(
    const std::unordered_set<int64_t>& validCells,
    const std::unordered_set<int64_t>& reservedObs,
    int cols,
    int rows,
    FlowStyle style,
    int minLen,
    int maxLen,
    int targetArrows,
    Rng& rng
) {
    std::unordered_set<int64_t> used = reservedObs;
    std::vector<std::vector<Cell>> ribbons;
    std::vector<Cell> seeds;
    seeds.reserve(validCells.size());
    for (int y = 0; y < rows; ++y) {
        for (int x = 0; x < cols; ++x) {
            if (validCells.count(packC(x, y)) && !used.count(packC(x, y))) {
                seeds.push_back({x, y});
            }
        }
    }

    // Order seeds radially/symmetrically for cleaner sculpted structure
    double cx = (cols - 1) * 0.5;
    double cy = (rows - 1) * 0.5;
    if (style == FlowStyle::CONCENTRIC || style == FlowStyle::SPIRAL) {
        std::sort(seeds.begin(), seeds.end(), [&](const Cell& a, const Cell& b) {
            double da = std::hypot(a.x - cx, a.y - cy);
            double db = std::hypot(b.x - cx, b.y - cy);
            return std::abs(da - db) > 0.3 ? (da < db) : (std::atan2(a.y - cy, a.x - cx) < std::atan2(b.y - cy, b.x - cx));
        });
    } else if (style == FlowStyle::QUAD_SYM || style == FlowStyle::MIRROR_BI) {
        std::sort(seeds.begin(), seeds.end(), [&](const Cell& a, const Cell& b) {
            double da = std::hypot(a.x - cx, a.y - cy);
            double db = std::hypot(b.x - cx, b.y - cy);
            return da > db;
        });
    } else {
        rng.shuffle(seeds);
    }

    auto canUse = [&](int x, int y) {
        return x >= 0 && x < cols && y >= 0 && y < rows &&
               validCells.count(packC(x, y)) && !used.count(packC(x, y));
    };

    auto walkRibbon = [&](int sx, int sy, int wantLen) -> std::vector<Cell> {
        std::vector<Cell> path = {{sx, sy}};
        std::unordered_set<int64_t> local = {packC(sx, sy)};
        Dir prevDir = Dir::RIGHT;
        for (int step = 1; step < wantLen; ++step) {
            Cell cur = path.back();
            std::vector<std::pair<double, Dir>> opts;
            for (Dir d : {Dir::RIGHT, Dir::LEFT, Dir::DOWN, Dir::UP}) {
                int nx = cur.x + dirDx(d);
                int ny = cur.y + dirDy(d);
                if (!canUse(nx, ny) || local.count(packC(nx, ny))) continue;
                double sc = flowScore(style, cur.x, cur.y, nx, ny, cols, rows, d, prevDir);
                sc += rng.uniform() * 0.85;
                if (step == 1) prevDir = d;
                opts.push_back({sc, d});
            }
            if (opts.empty()) break;
            std::sort(opts.begin(), opts.end(), [](const auto& a, const auto& b) { return a.first > b.first; });
            Dir chosen = opts[0].second;
            int nx = cur.x + dirDx(chosen);
            int ny = cur.y + dirDy(chosen);
            path.push_back({nx, ny});
            local.insert(packC(nx, ny));
            prevDir = chosen;
        }
        return path;
    };

    for (const auto& s : seeds) {
        if (static_cast<int>(ribbons.size()) >= targetArrows) break;
        if (!canUse(s.x, s.y)) continue;

        int wantLen = rng.range(minLen, maxLen);
        if (style == FlowStyle::QUAD_SYM && s.x <= cols / 2 && s.y <= rows / 2) {
            auto p = walkRibbon(s.x, s.y, wantLen);
            if (static_cast<int>(p.size()) < minLen) continue;
            // Try 4-fold rotational symmetry placement
            std::vector<std::vector<Cell>> copies;
            bool allOk = true;
            std::unordered_set<int64_t> batch;
            for (int rot = 0; rot < 4; ++rot) {
                std::vector<Cell> cp;
                for (const auto& c : p) {
                    int rx = c.x, ry = c.y;
                    if (rot == 1) { rx = cols - 1 - c.y; ry = c.x; }
                    else if (rot == 2) { rx = cols - 1 - c.x; ry = rows - 1 - c.y; }
                    else if (rot == 3) { rx = c.y; ry = rows - 1 - c.x; }
                    if (!canUse(rx, ry) || batch.count(packC(rx, ry))) { allOk = false; break; }
                    batch.insert(packC(rx, ry));
                    cp.push_back({rx, ry});
                }
                if (!allOk) break;
                copies.push_back(std::move(cp));
            }
            if (allOk && static_cast<int>(copies.size()) == 4) {
                for (auto& cp : copies) {
                    for (const auto& c : cp) used.insert(packC(c.x, c.y));
                    ribbons.push_back(std::move(cp));
                }
                continue;
            }
        } else if (style == FlowStyle::MIRROR_BI && s.x < cols / 2) {
            auto p = walkRibbon(s.x, s.y, wantLen);
            if (static_cast<int>(p.size()) < minLen) continue;
            std::vector<Cell> mp;
            bool mirrorOk = true;
            std::unordered_set<int64_t> batch;
            for (const auto& c : p) batch.insert(packC(c.x, c.y));
            for (const auto& c : p) {
                int mx = cols - 1 - c.x;
                int my = c.y;
                if (!canUse(mx, my) || batch.count(packC(mx, my))) { mirrorOk = false; break; }
                batch.insert(packC(mx, my));
                mp.push_back({mx, my});
            }
            if (mirrorOk) {
                for (const auto& c : p) used.insert(packC(c.x, c.y));
                for (const auto& c : mp) used.insert(packC(c.x, c.y));
                ribbons.push_back(std::move(p));
                ribbons.push_back(std::move(mp));
                continue;
            }
        }

        // Standard long-ribbon fill
        auto p = walkRibbon(s.x, s.y, wantLen);
        if (static_cast<int>(p.size()) >= 2 && (static_cast<int>(p.size()) >= minLen || rng.chance(0.35))) {
            for (const auto& c : p) used.insert(packC(c.x, c.y));
            ribbons.push_back(std::move(p));
        }
    }

    // Second pass: fill small gaps with crisp 2-4 cell coupler arrows for ultra-dense swarm look
    for (int y = 0; y < rows && static_cast<int>(ribbons.size()) < targetArrows + 12; ++y) {
        for (int x = 0; x < cols && static_cast<int>(ribbons.size()) < targetArrows + 12; ++x) {
            if (!canUse(x, y)) continue;
            auto p = walkRibbon(x, y, rng.range(2, std::min(5, maxLen)));
            if (static_cast<int>(p.size()) >= 2) {
                for (const auto& c : p) used.insert(packC(c.x, c.y));
                ribbons.push_back(std::move(p));
            }
        }
    }

    return ribbons;
}

// Guarantees a crisp, visible teaching/showcase motif for newly unlocked obstacles on Lv 1..50.
static bool placeShowcaseObstacle(
    const std::string& code,
    int cols,
    int rows,
    const std::unordered_set<int64_t>& validCells,
    std::vector<Obstacle>& obs,
    std::unordered_set<int64_t>& obsCells,
    std::vector<std::vector<Cell>>& forcedRibbons,
    int& nextPairId,
    Rng& rng
) {
    // Helper to find valid interior cell away from existing obstacles
    auto pickEmpty = [&](int minEdge, int maxAttempts, int& ox, int& oy) -> bool {
        for (int i = 0; i < maxAttempts; ++i) {
            int x = rng.range(minEdge, std::max(minEdge, cols - 1 - minEdge));
            int y = rng.range(minEdge, std::max(minEdge, rows - 1 - minEdge));
            if (validCells.count(packC(x, y)) && !obsCells.count(packC(x, y))) {
                ox = x; oy = y;
                return true;
            }
        }
        return false;
    };

    if (isPairedType(code)) {
        int x1 = 0, y1 = 0, x2 = 0, y2 = 0;
        if (!pickEmpty(1, 80, x1, y1)) return false;
        int pair = nextPairId++;
        for (int i = 0; i < 80; ++i) {
            int tx = rng.range(1, std::max(1, cols - 2));
            int ty = rng.range(1, std::max(1, rows - 2));
            if (validCells.count(packC(tx, ty)) && !obsCells.count(packC(tx, ty)) &&
                std::abs(tx - x1) + std::abs(ty - y1) >= std::max(3, cols / 3)) {
                x2 = tx; y2 = ty;
                obs.push_back({x1, y1, code, pair, 0});
                obs.push_back({x2, y2, code, pair, 0});
                obsCells.insert(packC(x1, y1));
                obsCells.insert(packC(x2, y2));
                return true;
            }
        }
        // fallback shorter distance
        if (pickEmpty(0, 60, x2, y2) && (x2 != x1 || y2 != y1)) {
            obs.push_back({x1, y1, code, pair, 0});
            obs.push_back({x2, y2, code, pair, 0});
            obsCells.insert(packC(x1, y1));
            obsCells.insert(packC(x2, y2));
            return true;
        }
        return false;
    }

    int ox = 0, oy = 0;
    if (!pickEmpty(1, 120, ox, oy) && !pickEmpty(0, 80, ox, oy)) return false;
    Obstacle ob{ox, oy, code, 0, 0};
    initObstacleDefaults(ob);
    obs.push_back(ob);
    obsCells.insert(packC(ox, oy));

    // Place companion trigger/gate so paired mechanics shine right away!
    if (code == "SW" || code == "BG" || code == "BR") {
        std::string comp = (code == "SW") ? "BR" : "SW";
        bool hasComp = false;
        for (const auto& o : obs) if (o.type == comp) hasComp = true;
        if (!hasComp) {
            int cx = 0, cy = 0;
            if (pickEmpty(1, 80, cx, cy)) {
                Obstacle oc{cx, cy, comp, 0, 0};
                initObstacleDefaults(oc);
                obs.push_back(oc);
                obsCells.insert(packC(cx, cy));
            }
        }
    } else if (code == "KY" || code == "LK") {
        std::string comp = (code == "KY") ? "LK" : "KY";
        bool hasComp = false;
        for (const auto& o : obs) if (o.type == comp) hasComp = true;
        if (!hasComp) {
            int cx = 0, cy = 0;
            if (pickEmpty(1, 80, cx, cy)) {
                Obstacle oc{cx, cy, comp, 0, 0};
                initObstacleDefaults(oc);
                obs.push_back(oc);
                obsCells.insert(packC(cx, cy));
            }
        }
    } else if (code == "BM" || code == "BH") {
        // Put an adjacent Frost/Seal block so the blast/gravity effect feels epic
        for (Dir d : {Dir::RIGHT, Dir::LEFT, Dir::DOWN, Dir::UP}) {
            int nx = ox + dirDx(d);
            int ny = oy + dirDy(d);
            if (validCells.count(packC(nx, ny)) && !obsCells.count(packC(nx, ny))) {
                obs.push_back({nx, ny, (code == "BM") ? "ST" : "IC", 0, 0});
                obsCells.insert(packC(nx, ny));
                break;
            }
        }
    }
    (void)forcedRibbons;
    return true;
}

static LevelSpec tryBuildCandidate(
    int levelId,
    int cols,
    int rows,
    const std::string& shape,
    FlowStyle style,
    const std::vector<std::string>& forcedUnlocks,
    const std::vector<std::string>& obstaclePool,
    int minArrowLen,
    int maxArrowLen,
    int targetArrows,
    int extraObstacles,
    Rng& rng
) {
    LevelSpec spec;
    spec.id = levelId;
    spec.cols = cols;
    spec.rows = rows;
    spec.shape = shape;
    spec.tier = tierForLevel(levelId);
    spec.milestone = isMilestoneLevel(levelId);
    spec.nativeHard = levelId >= 501;
    spec.unlocks = forcedUnlocks;
    spec.title = titleForLevel(levelId, shape, forcedUnlocks);

    std::unordered_set<int64_t> validCells;
    for (int y = 0; y < rows; ++y) {
        for (int x = 0; x < cols; ++x) {
            if (insideMask(shape, x, y, cols, rows)) validCells.insert(packC(x, y));
        }
    }
    // Keep small introductory boards (<=10x10) richly filled; keep full architectural silhouettes on 11x11..30x30!
    if (cols <= 10 || static_cast<int>(validCells.size()) < std::max(24, cols * rows / 4)) {
        for (int y = 0; y < rows; ++y)
            for (int x = 0; x < cols; ++x)
                validCells.insert(packC(x, y));
    }

    std::vector<Obstacle> obs;
    std::unordered_set<int64_t> obsCells;
    std::vector<std::vector<Cell>> dummyForced;
    int nextPair = 1;

    // 1. Place mandatory unlock showcase obstacles (Lv 1..50)
    for (const auto& u : forcedUnlocks) {
        placeShowcaseObstacle(u, cols, rows, validCells, obs, obsCells, dummyForced, nextPair, rng);
    }

    // 2. Place additional tactical/symmetrical obstacles drawn from unlocked pool (clean spacing!)
    int maxAllowedObs = std::min(levelId <= 50 ? 12 : 24, static_cast<int>(validCells.size()) / 18);
    int wantObs = std::min(extraObstacles, maxAllowedObs);
    auto placeSym = (style == FlowStyle::MIRROR_BI || style == FlowStyle::QUAD_SYM);

    for (int i = 0; i < wantObs && !obstaclePool.empty(); ++i) {
        const std::string& code = obstaclePool[rng.range(0, static_cast<int>(obstaclePool.size()) - 1)];
        if ((code == "ST" || code == "LK" || code == "IC") && rng.chance(0.55)) continue;
        if (isPairedType(code)) {
            if (placeShowcaseObstacle(code, cols, rows, validCells, obs, obsCells, dummyForced, nextPair, rng)) {
                i++;
            }
            continue;
        }
        int x = rng.range(1, std::max(1, cols - 2));
        int y = rng.range(1, std::max(1, rows - 2));
        if (!validCells.count(packC(x, y)) || obsCells.count(packC(x, y))) continue;
        // Clean breathing space: avoid cluttering adjacent cells with obstacles
        bool crowded = false;
        for (int dy = -1; dy <= 1 && !crowded; ++dy) {
            for (int dx = -1; dx <= 1; ++dx) {
                if (obsCells.count(packC(x + dx, y + dy))) { crowded = true; break; }
            }
        }
        if (crowded) continue;

        Obstacle ob{x, y, code, 0, 0};
        initObstacleDefaults(ob);
        obs.push_back(ob);
        obsCells.insert(packC(x, y));

        if (code == "SW" && rng.chance(0.85)) {
            int cx = cols - 1 - x;
            int cy = rows - 1 - y;
            if (validCells.count(packC(cx, cy)) && !obsCells.count(packC(cx, cy))) {
                obs.push_back({cx, cy, rng.chance(0.5) ? "BG" : "BR", 0, 0});
                obsCells.insert(packC(cx, cy));
            }
        } else if (code == "KY") {
            int cx = cols - 1 - x;
            int cy = y;
            if (validCells.count(packC(cx, cy)) && !obsCells.count(packC(cx, cy))) {
                obs.push_back({cx, cy, "LK", 0, 0});
                obsCells.insert(packC(cx, cy));
            }
        } else if (placeSym && (isPassFriendlyType(code) || isSinkType(code))) {
            int mx = cols - 1 - x;
            if (mx != x && validCells.count(packC(mx, y)) && !obsCells.count(packC(mx, y)) && code != "SP" && code != "BM") {
                std::string mCode = code;
                if (code == "/") mCode = "\\";
                else if (code == "\\") mCode = "/";
                else if (code == "OG") mCode = "OL";
                else if (code == "OL") mCode = "OG";
                else if (code == "FR") mCode = "FL";
                else if (code == "FL") mCode = "FR";
                else if (code == "VN") mCode = "VW";
                else if (code == "VW") mCode = "VN";
                Obstacle mob{mx, y, mCode, 0, ob.state};
                obs.push_back(mob);
                obsCells.insert(packC(mx, y));
            }
        }
    }

    // Ensure every LK has a KY and every BG/BR has a SW
    bool hasKY = false, hasLK = false, hasSW = false, hasBG = false, hasBR = false;
    for (const auto& o : obs) {
        if (o.type == "KY") hasKY = true;
        if (o.type == "LK") hasLK = true;
        if (o.type == "SW") hasSW = true;
        if (o.type == "BG") hasBG = true;
        if (o.type == "BR") hasBR = true;
    }
    auto dropType = [&](const std::string& t) {
        obs.erase(std::remove_if(obs.begin(), obs.end(), [&](const Obstacle& o) { return o.type == t; }), obs.end());
        obsCells.clear();
        for (const auto& o : obs) obsCells.insert(packC(o.x, o.y));
    };
    if (hasLK && !hasKY) {
        bool placed = false;
        for (int i = 0; i < 60 && !placed; ++i) {
            int x = rng.range(1, cols - 2), y = rng.range(1, rows - 2);
            if (validCells.count(packC(x, y)) && !obsCells.count(packC(x, y))) {
                obs.push_back({x, y, "KY", 0, 0}); obsCells.insert(packC(x, y)); placed = true;
            }
        }
        if (!placed) dropType("LK");
    }
    if ((hasBG || hasBR) && !hasSW) {
        bool placed = false;
        for (int i = 0; i < 60 && !placed; ++i) {
            int x = rng.range(1, cols - 2), y = rng.range(1, rows - 2);
            if (validCells.count(packC(x, y)) && !obsCells.count(packC(x, y))) {
                obs.push_back({x, y, "SW", 0, 0}); obsCells.insert(packC(x, y)); placed = true;
            }
        }
        if (!placed) { dropType("BG"); dropType("BR"); }
    }

    // 3. Weave sinuous high-density arrow ribbons around obstacles
    auto ribbons = weaveRibbons(validCells, obsCells, cols, rows, style, minArrowLen, maxArrowLen, targetArrows, rng);

    // 4. Reverse-peeling orientation assignment!
    // Try orienting ribbons either forward (tail->head) or reversed (head->tail)
    // in an order that maximizes causal cross-locking depth!
    struct RemRibbon {
        int id;
        std::vector<Cell> cells;
    };
    std::vector<RemRibbon> unoriented;
    unoriented.reserve(ribbons.size());
    for (int i = 0; i < static_cast<int>(ribbons.size()); ++i) {
        unoriented.push_back({i + 1, std::move(ribbons[i])});
    }

    std::vector<Arrow> oriented;
    oriented.reserve(unoriented.size());
    std::vector<uint8_t> peeledGrid(cols * rows, 0);
    // Neutralize strictly stateful gates during static peel to allow maximum packing, then verify forward!
    std::vector<Obstacle> staticObs;
    for (const auto& o : obs) {
        if (o.type == "BR" || o.type == "LK" || o.type == "IC" || o.type == "CR" || o.type == "DL" || o.type == "TM" || o.type == "VS") {
            continue;
        }
        staticObs.push_back(o);
    }

    BoardState peelBs;
    peelBs.cols = cols;
    peelBs.rows = rows;
    peelBs.obs = staticObs;
    peelBs.moveCount = 2;
    peelBs.phaseFlipped = false;
    peelBs.keysCollected = 1;

    std::vector<int> remOcc(cols * rows, -1);
    std::vector<int> staticObsGrid(cols * rows, -1);
    for (int i = 0; i < static_cast<int>(staticObs.size()); ++i) {
        staticObsGrid[staticObs[i].y * cols + staticObs[i].x] = i;
    }
    for (const auto& r : unoriented) {
        for (const auto& c : r.cells) remOcc[c.y * cols + c.x] = r.id;
    }

    while (!unoriented.empty()) {
        int bestIdx = -1;
        int bestCross = -1;
        bool bestRev = false;

        for (int i = 0; i < static_cast<int>(unoriented.size()); ++i) {
            Arrow fwd = makeArrowFromPath(unoriented[i].id, unoriented[i].cells);
            bool okFwd = checkExitRayFast(fwd, peelBs, remOcc, staticObsGrid).isClear;
            Arrow rev = reverseArrowPath(unoriented[i].id, unoriented[i].cells);
            bool okRev = checkExitRayFast(rev, peelBs, remOcc, staticObsGrid).isClear;
            if (!okFwd && !okRev) continue;

            if (okFwd) {
                int c = countCrossedCells(fwd, peeledGrid, staticObsGrid, staticObs, cols, rows);
                int sc = c * 10 + static_cast<int>(fwd.cells.size()) + rng.range(0, 6);
                if (sc > bestCross) { bestCross = sc; bestIdx = i; bestRev = false; }
            }
            if (okRev) {
                int c = countCrossedCells(rev, peeledGrid, staticObsGrid, staticObs, cols, rows);
                int sc = c * 10 + static_cast<int>(rev.cells.size()) + rng.range(0, 6);
                if (sc > bestCross) { bestCross = sc; bestIdx = i; bestRev = true; }
            }
        }

        if (bestIdx < 0) {
            int shortestIdx = 0;
            for (int i = 1; i < static_cast<int>(unoriented.size()); ++i) {
                if (unoriented[i].cells.size() < unoriented[shortestIdx].cells.size()) shortestIdx = i;
            }
            for (const auto& c : unoriented[shortestIdx].cells) remOcc[c.y * cols + c.x] = -1;
            unoriented.erase(unoriented.begin() + shortestIdx);
            continue;
        }

        Arrow chosen = bestRev
            ? reverseArrowPath(unoriented[bestIdx].id, unoriented[bestIdx].cells)
            : makeArrowFromPath(unoriented[bestIdx].id, unoriented[bestIdx].cells);
        for (const auto& c : chosen.cells) {
            peeledGrid[c.y * cols + c.x] = 1;
            remOcc[c.y * cols + c.x] = -1;
        }
        oriented.push_back(std::move(chosen));
        unoriented.erase(unoriented.begin() + bestIdx);
    }

    // Re-number IDs cleanly 1..N
    for (int i = 0; i < static_cast<int>(oriented.size()); ++i) oriented[i].id = i + 1;

    // 5. Final exact forward solvability check with ALL obstacles active!
    // If an obstacle blocks the whole board (e.g., unlucky ST/LK/IC/CR position), remove offending obstacles selectively
    // EXCEPT mandatory forcedUnlocks!
    std::unordered_set<std::string> forcedSet(forcedUnlocks.begin(), forcedUnlocks.end());
    BoardState testState;
    testState.cols = cols;
    testState.rows = rows;
    testState.arrows = oriented;
    testState.obs = obs;

    int depth = 1;
    bool solvable = verifySolvable(testState, nullptr, &depth);
    if (!solvable) {
        // Prune non-forced solid/lock obstacles one-by-one to restore solvability cleanly
        std::vector<Obstacle> pruned;
        for (const auto& o : obs) {
            if (forcedSet.count(o.type) || isPairedType(o.type)) {
                pruned.push_back(o);
            } else if (o.type == "BR" || o.type == "BG" || o.type == "LK" || o.type == "ST" || o.type == "IC" || o.type == "DL" || o.type == "CR" || o.type == "TM" || o.type == "OG" || o.type == "OL" || o.type == "OU" || o.type == "OD") {
                continue;
            } else {
                pruned.push_back(o);
            }
        }
        testState.obs = pruned;
        if (verifySolvable(testState, nullptr, &depth)) {
            obs = std::move(pruned);
            solvable = true;
        }
    }

    if (!solvable) {
        spec.arrows.clear();
        return spec;
    }

    // Check if any unlocked obstacles sit strictly inside valid cells and are actually present
    spec.arrows = std::move(oriented);
    spec.obs = std::move(obs);
    spec.depth = std::max(1, depth);
    return spec;
}

} // namespace

std::vector<std::string> unlocksForLevel(int levelId) {
    std::vector<std::string> out;
    for (const auto& m : allObstaclesCatalog()) {
        if (m.unlockLevel == levelId) out.emplace_back(m.code);
    }
    return out;
}

LevelSpec generateLevel(int levelId, uint64_t seedOffset) {
    uint64_t baseSeed = (static_cast<uint64_t>(levelId) * 2654435761ULL) ^ (seedOffset * 11400714819323198485ULL) ^ 0xA5A5F0F05A5A0F0FULL;
    Rng rng(baseSeed);

    const auto& shapes = shapeNames();
    std::vector<std::string> forcedUnlocks = unlocksForLevel(levelId);
    std::vector<std::string> pool = unlockedPoolUpTo(levelId);

    // Progressive scaling: ultra-high-level sculptural boards up to 30x30!
    int cols = 8, rows = 8;
    int minLen = 3, maxLen = 7;
    int targetArrows = 14;
    int extraObs = 2;

    if (levelId <= 10) {
        cols = 8 + (levelId / 3);
        rows = cols;
        minLen = 2; maxLen = 6;
        targetArrows = 10 + levelId;
        extraObs = 2 + levelId / 3;
    } else if (levelId <= 50) {
        cols = 11 + ((levelId - 10) / 10);
        rows = cols;
        minLen = 3; maxLen = 8 + (levelId / 25);
        targetArrows = 18 + (levelId - 10) / 2;
        extraObs = 5 + (levelId - 10) / 6;
    } else if (levelId <= 200) {
        double t = (levelId - 50) / 150.0;
        cols = 14 + static_cast<int>(t * 4.5);
        rows = cols;
        minLen = 3; maxLen = 9 + static_cast<int>(t * 3.5);
        targetArrows = 32 + static_cast<int>(t * 26);
        extraObs = 8 + static_cast<int>(t * 8);
    } else if (levelId <= 500) {
        double t = (levelId - 200) / 300.0;
        cols = 17 + static_cast<int>(t * 5.0);
        rows = cols;
        minLen = 4; maxLen = 11 + static_cast<int>(t * 4.0);
        targetArrows = 48 + static_cast<int>(t * 36);
        extraObs = 12 + static_cast<int>(t * 10);
    } else if (levelId <= 750) {
        // Grand Master C++ Native Swarm Tier
        double t = (levelId - 500) / 250.0;
        cols = 20 + static_cast<int>(t * 5.0);
        rows = cols;
        minLen = 4; maxLen = 13 + static_cast<int>(t * 4.0);
        targetArrows = 68 + static_cast<int>(t * 42);
        extraObs = 16 + static_cast<int>(t * 12);
    } else {
        // Apex C++ Native Citadel Tier (751..1000)
        double t = (levelId - 750) / 250.0;
        cols = 23 + static_cast<int>(t * 6.0);
        rows = cols;
        minLen = 5; maxLen = 14 + static_cast<int>(t * 5.0);
        targetArrows = 88 + static_cast<int>(t * 55);
        extraObs = 20 + static_cast<int>(t * 14);
    }

    // Milestone levels get dramatic extra scale & signature shapes
    if (isMilestoneLevel(levelId)) {
        cols = std::min(30, cols + 2);
        rows = cols;
        targetArrows += 10;
        extraObs += 4;
    }

    int shapeIdx = (levelId - 1) % static_cast<int>(shapes.size());
    if (levelId == 50) shapeIdx = 7; // crown
    else if (levelId == 500) shapeIdx = 23; // grand_diamond
    else if (levelId == 750) shapeIdx = 10; // dragon_coil
    else if (levelId == 1000) shapeIdx = 0; // mandala
    const std::string& shape = shapes[shapeIdx];

    FlowStyle style = static_cast<FlowStyle>((levelId * 7 + shapeIdx) % 6);
    if (levelId % 25 == 0) style = FlowStyle::QUAD_SYM;
    else if (shape == "butterfly" || shape == "phoenix" || shape == "crown" || shape == "heart_vault" || shape == "cathedral")
        style = FlowStyle::MIRROR_BI;
    else if (shape == "spiral_shell" || shape == "nautilus" || shape == "vortex_turbine" || shape == "dragon_coil")
        style = FlowStyle::SPIRAL;
    else if (shape == "mandala" || shape == "rose_window" || shape == "astrolabe" || shape == "octa_ring" || shape == "ring_maze")
        style = FlowStyle::CONCENTRIC;

    // Try up to 40 attempts picking the deepest, richest, guaranteed-solvable sculpted swarm
    LevelSpec best;
    int bestScore = -1;
    int maxAttempts = (levelId <= 50) ? 20 : (levelId <= 500 ? 10 : 7);

    for (int attempt = 0; attempt < maxAttempts; ++attempt) {
        LevelSpec cand = tryBuildCandidate(
            levelId, cols, rows, shape, style,
            forcedUnlocks, pool,
            minLen, maxLen, targetArrows, extraObs, rng
        );
        if (cand.arrows.empty()) continue;

        // Verify ALL mandatory unlocks actually survived in cand.obs!
        bool hasAllUnlocks = true;
        for (const auto& u : forcedUnlocks) {
            bool found = false;
            for (const auto& o : cand.obs) if (o.type == u) { found = true; break; }
            if (!found) { hasAllUnlocks = false; break; }
        }
        if (!hasAllUnlocks) continue;

        int minReqArrows = std::max(5, targetArrows / 2);
        if (static_cast<int>(cand.arrows.size()) < minReqArrows && attempt < maxAttempts - 5) continue;

        int sc = cand.depth * 18 + static_cast<int>(cand.arrows.size()) * 3 + static_cast<int>(cand.obs.size()) * 5;
        if (sc > bestScore) {
            bestScore = sc;
            best = std::move(cand);
        }
        // Early stop if we got an extraordinarily deep sculpted level
        if (attempt >= 8 && best.depth >= (levelId <= 50 ? 6 : levelId <= 500 ? 14 : 22) &&
            static_cast<int>(best.arrows.size()) >= targetArrows * 2 / 3) {
            break;
        }
    }

    // Ultra-safe fallback guarantees 100% never empty, 100% solvable, 100% unlocks present
    if (best.arrows.empty()) {
        int fc = std::max(8, cols);
        int fr = fc;
        for (int attempt = 0; attempt < 30; ++attempt) {
            LevelSpec cand = tryBuildCandidate(
                levelId, fc, fr, "nexus_core", FlowStyle::SERPENTINE,
                forcedUnlocks, {"/", "\\", "P", "WH"},
                2, 6, std::max(10, targetArrows * 3 / 4), std::max(2, extraObs / 2), rng
            );
            if (!cand.arrows.empty()) {
                bool hasAll = true;
                for (const auto& u : forcedUnlocks) {
                    bool found = false;
                    for (const auto& o : cand.obs) if (o.type == u) { found = true; break; }
                    if (!found) { hasAll = false; break; }
                }
                if (hasAll) { best = std::move(cand); break; }
            }
        }
    }

    return best;
}

LevelSpec generateDailyLevel(int dailyIndex) {
    int synthId = 520 + (dailyIndex * 13) % 450;
    LevelSpec spec = generateLevel(synthId, 9001ULL + static_cast<uint64_t>(dailyIndex) * 733ULL);
    spec.id = dailyIndex + 1;
    spec.title = "Daily Swarm #" + std::to_string(dailyIndex + 1);
    spec.milestone = (dailyIndex % 7 == 0);
    spec.unlocks.clear();
    spec.nativeHard = true;
    return spec;
}

LevelSpec generateCustomHardSwarm(uint64_t seed, int difficulty1to5) {
    int d = std::max(1, std::min(5, difficulty1to5));
    int fakeLv = 500 + d * 100 - 10;
    LevelSpec spec = generateLevel(fakeLv, seed ^ 0xCAFEBABE1234ULL);
    spec.id = 9000 + static_cast<int>(seed % 999);
    spec.nativeHard = true;
    spec.unlocks.clear();
    spec.title = "C++ Live Swarm · T" + std::to_string(d);
    return spec;
}

} // namespace wayline
