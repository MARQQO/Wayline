#include "wayline_engine.h"

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstdlib>
#include <sstream>
#include <unordered_set>

namespace wayline {

namespace {

const Obstacle* findPartner(const std::vector<Obstacle>& obs, const Obstacle& src) {
    for (const auto& o : obs) {
        if (o.type == src.type && o.pair == src.pair && (o.x != src.x || o.y != src.y)) {
            return &o;
        }
    }
    return nullptr;
}

inline bool isBarrierForState(const Obstacle& ob, const BoardState& st) {
    const auto& t = ob.type;
    if (t == "ST" || t == "IC") return true;
    if (t == "CR" || t == "DL") return ob.state > 0;
    if (t == "BG") return st.phaseFlipped;
    if (t == "BR") return !st.phaseFlipped;
    if (t == "LK") return st.keysCollected <= 0;
    if (t == "TM") return ((ob.state + st.moveCount) & 1) != 0;
    if (t == "VS") return st.moveCount < 1;
    return false;
}

static std::string jsonEscape(const std::string& s) {
    std::string out;
    out.reserve(s.size() + 4);
    for (char c : s) {
        switch (c) {
            case '\\': out += "\\\\"; break;
            case '"': out += "\\\""; break;
            case '\n': out += "\\n"; break;
            case '\r': out += "\\r"; break;
            case '\t': out += "\\t"; break;
            default: out.push_back(c); break;
        }
    }
    return out;
}

static void buildGrids(
    const BoardState& state,
    std::vector<int>& occGrid,
    std::vector<int>& obsGrid
) {
    int total = state.cols * state.rows;
    occGrid.assign(total, -1);
    obsGrid.assign(total, -1);
    for (const auto& a : state.arrows) {
        for (const auto& c : a.cells) {
            if (c.x >= 0 && c.x < state.cols && c.y >= 0 && c.y < state.rows) {
                occGrid[c.y * state.cols + c.x] = a.id;
            }
        }
    }
    for (int i = 0; i < static_cast<int>(state.obs.size()); ++i) {
        const auto& o = state.obs[i];
        if (o.x >= 0 && o.x < state.cols && o.y >= 0 && o.y < state.rows) {
            obsGrid[o.y * state.cols + o.x] = i;
        }
    }
}

} // namespace

RayResult checkExitRayFast(
    const Arrow& arrow,
    const BoardState& state,
    const std::vector<int>& occGrid,
    const std::vector<int>& obsGrid
) {
    RayResult res;
    if (arrow.cells.empty()) return res;

    const int cols = state.cols;
    const int rows = state.rows;
    const int totalCells = cols * rows;

    // Compact visited bitmask per cell: 4 dirs x 2 phase states = 8 bits per cell
    thread_local std::vector<uint8_t> visitMask;
    if (static_cast<int>(visitMask.size()) < totalCells) visitMask.resize(totalCells, 0);
    std::vector<int> touchedVisitIndices;
    touchedVisitIndices.reserve(64);

    Dir curDir = arrow.dir;
    int x = arrow.headX() + dirDx(curDir);
    int y = arrow.headY() + dirDy(curDir);
    res.waypoints.push_back({static_cast<float>(arrow.headX()), static_cast<float>(arrow.headY()), 0});

    const int maxSteps = totalCells * 3 + 48;
    int steps = 0;
    int phaseCharges = 0;
    int phasedArrowId = -1;

    bool localPhaseFlipped = state.phaseFlipped;
    int localKeys = state.keysCollected;
    // Small vector for rare flip mirrors / turntables touched within a single ray
    std::vector<std::pair<int, int>> localFlipState;

    auto getLocalFlip = [&](int idx, int fallback) -> int {
        for (const auto& kv : localFlipState) if (kv.first == idx) return kv.second;
        return fallback;
    };
    auto setLocalFlip = [&](int idx, int val) {
        for (auto& kv : localFlipState) {
            if (kv.first == idx) { kv.second = val; return; }
        }
        localFlipState.emplace_back(idx, val);
    };

    auto cleanup = [&]() {
        for (int idx : touchedVisitIndices) visitMask[idx] = 0;
    };

    auto makeBlocked = [&](int blockerId, int bx, int by, bool byObs) {
        cleanup();
        RayResult blk;
        blk.isClear = false;
        blk.blockerArrowId = blockerId;
        blk.hitCellX = bx;
        blk.hitCellY = by;
        blk.blockedByObstacle = byObs;
        return blk;
    };

    while (x >= 0 && x < cols && y >= 0 && y < rows) {
        steps++;
        int ci = y * cols + x;
        uint8_t bit = static_cast<uint8_t>(1u << ((static_cast<int>(curDir) << 1) | (phaseCharges > 0 ? 1 : 0)));
        if (steps > maxSteps) return makeBlocked(arrow.id, x, y, true);
        if (visitMask[ci] & bit) {
            // Allow second pass ONLY if crossing a different phased arrow or MD/TR flipped locally
            if (localFlipState.empty() && phasedArrowId == -1) {
                return makeBlocked(arrow.id, x, y, true);
            }
        } else {
            if (visitMask[ci] == 0) touchedVisitIndices.push_back(ci);
            visitMask[ci] |= bit;
        }

        int obIdx = obsGrid[ci];
        if (obIdx >= 0) {
            const Obstacle& ob = state.obs[obIdx];
            const std::string& t = ob.type;

            if (t == "P") {
                res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 0});
                res.isClear = true; res.exitDir = curDir;
                res.absorbedByPortal = true; res.hasPortalCell = true;
                res.portalX = static_cast<float>(x); res.portalY = static_cast<float>(y);
                res.events.push_back({x, y, "portal"});
                cleanup(); return res;
            }
            if (t == "BH") {
                res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 0});
                res.touched.push_back({x, y, t});
                res.events.push_back({x, y, "blackhole"});
                res.isClear = true; res.exitDir = curDir;
                res.absorbedByPortal = true; res.hasPortalCell = true;
                res.portalX = static_cast<float>(x); res.portalY = static_cast<float>(y);
                cleanup(); return res;
            }
            if (t == "SP") {
                res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 0});
                res.touched.push_back({x, y, t});
                res.events.push_back({x, y, "seal_sink"});
                res.isClear = true; res.exitDir = curDir;
                res.absorbedByPortal = true; res.hasPortalCell = true;
                res.portalX = static_cast<float>(x); res.portalY = static_cast<float>(y);
                cleanup(); return res;
            }
            if (t == "BM") {
                res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 0});
                res.touched.push_back({x, y, t});
                res.events.push_back({x, y, "bomb"});
                res.isClear = true; res.exitDir = curDir;
                res.absorbedByPortal = true; res.hasPortalCell = true;
                res.portalX = static_cast<float>(x); res.portalY = static_cast<float>(y);
                cleanup(); return res;
            }
            if (t == "VS") {
                if (state.moveCount >= 1) {
                    res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 0});
                    res.events.push_back({x, y, "portal"});
                    res.isClear = true; res.exitDir = curDir;
                    res.absorbedByPortal = true; res.hasPortalCell = true;
                    res.portalX = static_cast<float>(x); res.portalY = static_cast<float>(y);
                    cleanup(); return res;
                }
                return makeBlocked(-1, x, y, true);
            }
            if (t == "MG") {
                if (steps <= 3) {
                    res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 0});
                    res.events.push_back({x, y, "magnet"});
                    res.isClear = true; res.exitDir = curDir;
                    res.absorbedByPortal = true; res.hasPortalCell = true;
                    res.portalX = static_cast<float>(x); res.portalY = static_cast<float>(y);
                    cleanup(); return res;
                }
                x += dirDx(curDir); y += dirDy(curDir); continue;
            }
            if (t == "WH" || t == "WB" || t == "RW") {
                const Obstacle* partner = findPartner(state.obs, ob);
                res.events.push_back({x, y, "warp"});
                if (!partner) {
                    res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 0});
                    res.isClear = true; res.exitDir = curDir;
                    res.absorbedByPortal = true; res.hasPortalCell = true;
                    res.portalX = static_cast<float>(x); res.portalY = static_cast<float>(y);
                    cleanup(); return res;
                }
                res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 1});
                res.waypoints.push_back({static_cast<float>(partner->x), static_cast<float>(partner->y), 2});
                res.events.push_back({partner->x, partner->y, "warp"});
                if (t == "WB") curDir = rotCW(curDir);
                else if (t == "RW") curDir = reverseDir(curDir);
                x = partner->x + dirDx(curDir);
                y = partner->y + dirDy(curDir);
                continue;
            }
            if (t == "/") {
                res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 0});
                res.events.push_back({x, y, "mirror"});
                curDir = reflectSlash(curDir);
                x += dirDx(curDir); y += dirDy(curDir); continue;
            }
            if (t == "\\") {
                res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 0});
                res.events.push_back({x, y, "mirror"});
                curDir = reflectBackslash(curDir);
                x += dirDx(curDir); y += dirDy(curDir); continue;
            }
            if (t == "MD") {
                int stVal = getLocalFlip(obIdx, ob.state);
                bool isSlash = (stVal & 1) == 0;
                res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 0});
                res.events.push_back({x, y, "mirror"});
                res.touched.push_back({x, y, t});
                setLocalFlip(obIdx, stVal ^ 1);
                curDir = isSlash ? reflectSlash(curDir) : reflectBackslash(curDir);
                x += dirDx(curDir); y += dirDy(curDir); continue;
            }
            if (t == "CM") {
                bool isSlash = ((ob.state + state.moveCount) & 1) == 0;
                res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 0});
                res.events.push_back({x, y, "mirror"});
                curDir = isSlash ? reflectSlash(curDir) : reflectBackslash(curDir);
                x += dirDx(curDir); y += dirDy(curDir); continue;
            }
            if (t == "VN") {
                res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 0});
                res.events.push_back({x, y, "mirror"});
                curDir = rotCW(curDir);
                x += dirDx(curDir); y += dirDy(curDir); continue;
            }
            if (t == "VW") {
                res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 0});
                res.events.push_back({x, y, "mirror"});
                curDir = rotCCW(curDir);
                x += dirDx(curDir); y += dirDy(curDir); continue;
            }
            if (t == "PM") {
                if (curDir == Dir::UP) {
                    res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 0});
                    res.events.push_back({x, y, "mirror"});
                    curDir = Dir::RIGHT;
                } else if (curDir == Dir::DOWN) {
                    res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 0});
                    res.events.push_back({x, y, "mirror"});
                    curDir = Dir::LEFT;
                }
                x += dirDx(curDir); y += dirDy(curDir); continue;
            }
            if (t == "SL") {
                res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 0});
                res.events.push_back({x, y, "mirror"});
                Dir shift = rotCW(curDir);
                int sx = x + dirDx(shift);
                int sy = y + dirDy(shift);
                if (sx < 0 || sx >= cols || sy < 0 || sy >= rows) {
                    float extra = static_cast<float>(std::max(cols, rows) + arrow.cells.size() + 2);
                    res.waypoints.push_back({sx + dirDx(shift) * extra, sy + dirDy(shift) * extra, 0});
                    res.isClear = true; res.exitDir = shift;
                    cleanup(); return res;
                }
                int sci = sy * cols + sx;
                if (obsGrid[sci] >= 0 && isBarrierForState(state.obs[obsGrid[sci]], state)) {
                    return makeBlocked(-1, sx, sy, true);
                }
                int sHit = occGrid[sci];
                if (sHit >= 0 && sHit != phasedArrowId) {
                    if (phaseCharges > 0) {
                        phaseCharges--; phasedArrowId = sHit;
                        res.events.push_back({sx, sy, "phase"});
                    } else {
                        return makeBlocked(sHit, sx, sy, false);
                    }
                }
                res.waypoints.push_back({static_cast<float>(sx), static_cast<float>(sy), 0});
                x = sx + dirDx(curDir); y = sy + dirDy(curDir); continue;
            }
            if (t == "ST" || t == "IC") return makeBlocked(-1, x, y, true);
            if (t == "CR" || t == "DL") {
                if (ob.state > 0) return makeBlocked(-1, x, y, true);
                x += dirDx(curDir); y += dirDy(curDir); continue;
            }
            if (t == "CG") {
                res.touched.push_back({x, y, t});
                res.events.push_back({x, y, "shatter"});
                x += dirDx(curDir); y += dirDy(curDir); continue;
            }
            if (t == "OG") { if (curDir != Dir::RIGHT) return makeBlocked(-1, x, y, true); x += dirDx(curDir); y += dirDy(curDir); continue; }
            if (t == "OL") { if (curDir != Dir::LEFT) return makeBlocked(-1, x, y, true); x += dirDx(curDir); y += dirDy(curDir); continue; }
            if (t == "OU") { if (curDir != Dir::UP) return makeBlocked(-1, x, y, true); x += dirDx(curDir); y += dirDy(curDir); continue; }
            if (t == "OD") { if (curDir != Dir::DOWN) return makeBlocked(-1, x, y, true); x += dirDx(curDir); y += dirDy(curDir); continue; }
            if (t == "SW") {
                res.touched.push_back({x, y, t});
                res.events.push_back({x, y, "switch"});
                localPhaseFlipped = !localPhaseFlipped;
                x += dirDx(curDir); y += dirDy(curDir); continue;
            }
            if (t == "BG") { if (localPhaseFlipped) return makeBlocked(-1, x, y, true); x += dirDx(curDir); y += dirDy(curDir); continue; }
            if (t == "BR") { if (!localPhaseFlipped) return makeBlocked(-1, x, y, true); x += dirDx(curDir); y += dirDy(curDir); continue; }
            if (t == "KY") {
                res.touched.push_back({x, y, t});
                res.events.push_back({x, y, "key"});
                localKeys++;
                x += dirDx(curDir); y += dirDy(curDir); continue;
            }
            if (t == "LK") { if (localKeys <= 0) return makeBlocked(-1, x, y, true); x += dirDx(curDir); y += dirDy(curDir); continue; }
            if (t == "TM") { if (((ob.state + state.moveCount) & 1) != 0) return makeBlocked(-1, x, y, true); x += dirDx(curDir); y += dirDy(curDir); continue; }
            if (t == "FR" || t == "FL" || t == "FU" || t == "FD") {
                res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 0});
                res.events.push_back({x, y, "conveyor"});
                curDir = (t == "FR") ? Dir::RIGHT : (t == "FL") ? Dir::LEFT : (t == "FU") ? Dir::UP : Dir::DOWN;
                x += dirDx(curDir); y += dirDy(curDir); continue;
            }
            if (t == "TR") {
                int stVal = getLocalFlip(obIdx, ob.state);
                res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 0});
                res.events.push_back({x, y, "conveyor"});
                res.touched.push_back({x, y, t});
                curDir = cwIndexToDir(stVal);
                setLocalFlip(obIdx, (stVal + 1) & 3);
                x += dirDx(curDir); y += dirDy(curDir); continue;
            }
            if (t == "SZ") {
                res.events.push_back({x, y, "phase"});
                phaseCharges += 1;
                x += dirDx(curDir); y += dirDy(curDir); continue;
            }
            if (t == "FX") {
                res.waypoints.push_back({static_cast<float>(x), static_cast<float>(y), 3});
                res.events.push_back({x, y, "jump"});
                int nx = x + 2 * dirDx(curDir);
                int ny = y + 2 * dirDy(curDir);
                if (nx < 0 || nx >= cols || ny < 0 || ny >= rows) {
                    res.waypoints.push_back({static_cast<float>(nx), static_cast<float>(ny), 4});
                    float extra = static_cast<float>(std::max(cols, rows) + arrow.cells.size() + 2);
                    res.waypoints.push_back({nx + dirDx(curDir) * extra, ny + dirDy(curDir) * extra, 0});
                    res.isClear = true; res.exitDir = curDir;
                    cleanup(); return res;
                }
                res.waypoints.push_back({static_cast<float>(nx), static_cast<float>(ny), 4});
                x = nx; y = ny; continue;
            }
        }

        int hitId = occGrid[ci];
        if (hitId >= 0) {
            if (hitId != phasedArrowId) {
                if (phaseCharges > 0) {
                    phaseCharges--; phasedArrowId = hitId;
                    res.events.push_back({x, y, "phase"});
                } else {
                    return makeBlocked(hitId, x, y, false);
                }
            }
        } else {
            phasedArrowId = -1;
        }

        x += dirDx(curDir);
        y += dirDy(curDir);
    }

    float extra = static_cast<float>(std::max(cols, rows) + arrow.cells.size() + 2);
    res.waypoints.push_back({x + dirDx(curDir) * extra, y + dirDy(curDir) * extra, 0});
    res.isClear = true;
    res.exitDir = curDir;
    res.absorbedByPortal = false;
    cleanup();
    return res;
}

RayResult checkExitRay(const Arrow& arrow, const BoardState& state) {
    std::vector<int> occGrid, obsGrid;
    buildGrids(state, occGrid, obsGrid);
    return checkExitRayFast(arrow, state, occGrid, obsGrid);
}

void applyExit(int arrowId, const RayResult& ray, BoardState& state) {
    Arrow exited;
    bool found = false;
    for (auto it = state.arrows.begin(); it != state.arrows.end(); ++it) {
        if (it->id == arrowId) {
            exited = *it;
            state.arrows.erase(it);
            found = true;
            break;
        }
    }
    if (!found) return;

    state.moveCount += 1;

    std::vector<uint8_t> removeObs(state.obs.size(), 0);
    auto findObsIdx = [&](int ox, int oy) -> int {
        for (int i = 0; i < static_cast<int>(state.obs.size()); ++i) {
            if (state.obs[i].x == ox && state.obs[i].y == oy) return i;
        }
        return -1;
    };

    for (const auto& t : ray.touched) {
        int idx = findObsIdx(t.x, t.y);
        if (idx < 0) continue;
        Obstacle& ob = state.obs[idx];
        if (t.type == "MD") ob.state ^= 1;
        else if (t.type == "SP") ob.type = "ST";
        else if (t.type == "CG") removeObs[idx] = 1;
        else if (t.type == "SW") state.phaseFlipped = !state.phaseFlipped;
        else if (t.type == "KY") { state.keysCollected += 1; removeObs[idx] = 1; }
        else if (t.type == "TR") ob.state = (ob.state + 1) & 3;
        else if (t.type == "BH") {
            for (int j = 0; j < static_cast<int>(state.obs.size()); ++j) {
                const auto& o2 = state.obs[j];
                int dist = std::abs(o2.x - ob.x) + std::abs(o2.y - ob.y);
                if (dist == 1 && (o2.type == "IC" || o2.type == "CR" || o2.type == "DL" || o2.type == "CG")) {
                    removeObs[j] = 1;
                }
            }
        } else if (t.type == "BM") {
            removeObs[idx] = 1;
            for (int j = 0; j < static_cast<int>(state.obs.size()); ++j) {
                const auto& o2 = state.obs[j];
                int md = std::max(std::abs(o2.x - ob.x), std::abs(o2.y - ob.y));
                if (md <= 1 && (o2.type == "ST" || o2.type == "IC" || o2.type == "CR" || o2.type == "DL" || o2.type == "LK" || o2.type == "CG")) {
                    removeObs[j] = 1;
                }
            }
        }
    }

    for (int i = 0; i < static_cast<int>(state.obs.size()); ++i) {
        auto& ob = state.obs[i];
        if (!removeObs[i] && (ob.type == "CR" || ob.type == "DL")) {
            ob.state -= 1;
            if (ob.state <= 0) removeObs[i] = 1;
        } else if (!removeObs[i] && ob.type == "IC") {
            for (const auto& c : exited.cells) {
                if (std::abs(c.x - ob.x) + std::abs(c.y - ob.y) == 1) {
                    removeObs[i] = 1;
                    break;
                }
            }
        }
    }

    bool anyRem = false;
    for (uint8_t b : removeObs) if (b) { anyRem = true; break; }
    if (anyRem) {
        std::vector<Obstacle> kept;
        kept.reserve(state.obs.size());
        for (size_t i = 0; i < state.obs.size(); ++i) {
            if (!removeObs[i]) kept.push_back(std::move(state.obs[i]));
        }
        state.obs = std::move(kept);
    }
}

namespace {

int scoreCandidate(const Arrow& a, const RayResult& r) {
    int score = static_cast<int>(a.cells.size());
    for (const auto& t : r.touched) {
        if (t.type == "KY") score += 80;
        else if (t.type == "BM") score += 70;
        else if (t.type == "BH") score += 60;
        else if (t.type == "SW") score += 20;
        else if (t.type == "SP") score -= 40;
        else if (t.type == "MD") score -= 10;
        else if (t.type == "TR") score -= 5;
    }
    return score;
}

uint64_t hashBoardState(const BoardState& st) {
    uint64_t h = 1469598103934665603ULL;
    auto mix = [&](uint64_t v) { h ^= v; h *= 1099511628211ULL; };
    mix(static_cast<uint64_t>(st.moveCount & 1));
    mix(st.phaseFlipped ? 1 : 0);
    mix(static_cast<uint64_t>(st.keysCollected > 0 ? 1 : 0));
    for (const auto& a : st.arrows) mix(static_cast<uint64_t>(a.id));
    for (const auto& o : st.obs) {
        mix(static_cast<uint64_t>(o.x * 131 + o.y));
        mix(static_cast<uint64_t>(o.state));
        if (!o.type.empty()) mix(static_cast<uint64_t>(o.type[0] * 31 + (o.type.size() > 1 ? o.type[1] : 0)));
    }
    return h;
}

} // namespace

int findHintArrowId(const BoardState& state) {
    std::vector<int> occGrid, obsGrid;
    buildGrids(state, occGrid, obsGrid);
    int bestId = -1;
    int bestScore = -100000;
    std::vector<std::pair<int, int>> candidates;
    for (const auto& a : state.arrows) {
        RayResult r = checkExitRayFast(a, state, occGrid, obsGrid);
        if (r.isClear) {
            int sc = scoreCandidate(a, r);
            candidates.push_back({sc, a.id});
            if (sc > bestScore) { bestScore = sc; bestId = a.id; }
        }
    }
    if (candidates.size() <= 1 || state.arrows.size() > 60) return bestId;
    std::sort(candidates.begin(), candidates.end(), [](const auto& x, const auto& y) { return x.first > y.first; });
    for (int i = 0; i < std::min<int>(4, static_cast<int>(candidates.size())); ++i) {
        int aid = candidates[i].second;
        BoardState next = state;
        for (const auto& a : state.arrows) {
            if (a.id == aid) {
                applyExit(aid, checkExitRayFast(a, state, occGrid, obsGrid), next);
                if (verifySolvable(next, nullptr, nullptr)) return aid;
                break;
            }
        }
    }
    return bestId;
}

bool verifySolvable(const BoardState& initial, std::vector<int>* outSolution, int* outMaxChainDepth) {
    if (initial.arrows.empty()) {
        if (outSolution) outSolution->clear();
        if (outMaxChainDepth) *outMaxChainDepth = 0;
        return true;
    }

    bool hasStateful = false;
    for (const auto& o : initial.obs) {
        const auto& t = o.type;
        if (t == "MD" || t == "SP" || t == "CM" || t == "CG" || t == "BH" || t == "IC" ||
            t == "CR" || t == "DL" || t == "VS" || t == "SW" || t == "BG" || t == "BR" ||
            t == "KY" || t == "LK" || t == "TM" || t == "TR" || t == "BM") {
            hasStateful = true;
            break;
        }
    }

    std::vector<int> occGrid, obsGrid;

    if (!hasStateful) {
        BoardState cur = initial;
        buildGrids(cur, occGrid, obsGrid);
        std::vector<int> sol;
        sol.reserve(cur.arrows.size());
        int waves = 0;
        while (!cur.arrows.empty()) {
            std::vector<int> freeIndices;
            for (int i = 0; i < static_cast<int>(cur.arrows.size()); ++i) {
                if (checkExitRayFast(cur.arrows[i], cur, occGrid, obsGrid).isClear) freeIndices.push_back(i);
            }
            if (freeIndices.empty()) return false;
            waves++;
            std::vector<uint8_t> rm(cur.arrows.size(), 0);
            for (int idx : freeIndices) {
                rm[idx] = 1;
                sol.push_back(cur.arrows[idx].id);
                for (const auto& c : cur.arrows[idx].cells) occGrid[c.y * cur.cols + c.x] = -1;
            }
            std::vector<Arrow> nextArrows;
            nextArrows.reserve(cur.arrows.size() - freeIndices.size());
            for (size_t i = 0; i < cur.arrows.size(); ++i) {
                if (!rm[i]) nextArrows.push_back(std::move(cur.arrows[i]));
            }
            cur.arrows = std::move(nextArrows);
            cur.moveCount += static_cast<int>(freeIndices.size());
        }
        if (outSolution) *outSolution = std::move(sol);
        if (outMaxChainDepth) *outMaxChainDepth = waves;
        return true;
    }

    // Pass 1: fast heuristic sequential rollouts with incremental flat grids
    for (int strat = 0; strat < 3; ++strat) {
        BoardState cur = initial;
        buildGrids(cur, occGrid, obsGrid);
        std::vector<int> sol;
        sol.reserve(cur.arrows.size());
        bool ok = true;
        int waves = 0;
        int lastWaveRem = 0;
        int stepInWave = 0;

        while (!cur.arrows.empty()) {
            int bestIdx = -1;
            int bestSc = -1000000;
            RayResult bestRay;
            int freeCount = 0;

            for (int i = 0; i < static_cast<int>(cur.arrows.size()); ++i) {
                RayResult r = checkExitRayFast(cur.arrows[i], cur, occGrid, obsGrid);
                if (!r.isClear) continue;
                freeCount++;
                int sc = scoreCandidate(cur.arrows[i], r);
                if (strat == 1) sc = -sc;
                else if (strat == 2) sc = static_cast<int>(cur.arrows[i].cells.size()) * 2 + ((cur.arrows[i].id * 37) % 19);
                if (sc > bestSc) {
                    bestSc = sc;
                    bestIdx = i;
                    bestRay = std::move(r);
                }
            }
            if (bestIdx < 0) { ok = false; break; }
            if (stepInWave == 0) {
                lastWaveRem = std::max(1, freeCount);
                waves++;
            }
            stepInWave++;
            if (stepInWave >= lastWaveRem) stepInWave = 0;

            int pickId = cur.arrows[bestIdx].id;
            size_t prevObsSize = cur.obs.size();
            for (const auto& c : cur.arrows[bestIdx].cells) occGrid[c.y * cur.cols + c.x] = -1;
            bool obsStructural = false;
            for (const auto& t : bestRay.touched) {
                if (t.type == "CG" || t.type == "KY" || t.type == "BH" || t.type == "BM") { obsStructural = true; break; }
            }
            applyExit(pickId, bestRay, cur);
            if (obsStructural || cur.obs.size() != prevObsSize) {
                obsGrid.assign(cur.cols * cur.rows, -1);
                for (int i = 0; i < static_cast<int>(cur.obs.size()); ++i) {
                    obsGrid[cur.obs[i].y * cur.cols + cur.obs[i].x] = i;
                }
            }
            sol.push_back(pickId);
        }
        if (ok) {
            if (outSolution) *outSolution = std::move(sol);
            if (outMaxChainDepth) *outMaxChainDepth = std::max(1, waves);
            return true;
        }
    }

    // Pass 2: tight bounded DFS fallback (fast for tricky switch/single-use boards)
    std::unordered_set<uint64_t> seen;
    std::vector<int> path;
    int budget = 180;
    auto dfs = [&](auto&& self, const BoardState& st) -> bool {
        if (st.arrows.empty()) return true;
        if (--budget <= 0) return false;
        uint64_t h = hashBoardState(st);
        if (!seen.insert(h).second) return false;

        std::vector<int> og, bg;
        buildGrids(st, og, bg);
        std::vector<std::tuple<int, int, RayResult>> frees;
        for (const auto& a : st.arrows) {
            RayResult r = checkExitRayFast(a, st, og, bg);
            if (r.isClear) frees.emplace_back(scoreCandidate(a, r), a.id, std::move(r));
        }
        if (frees.empty()) return false;
        std::sort(frees.begin(), frees.end(), [](const auto& x, const auto& y) { return std::get<0>(x) > std::get<0>(y); });
        int branch = std::min<int>(3, static_cast<int>(frees.size()));
        for (int i = 0; i < branch; ++i) {
            BoardState next = st;
            int aid = std::get<1>(frees[i]);
            applyExit(aid, std::get<2>(frees[i]), next);
            path.push_back(aid);
            if (self(self, next)) return true;
            path.pop_back();
        }
        return false;
    };

    if (dfs(dfs, initial)) {
        if (outSolution) *outSolution = path;
        if (outMaxChainDepth) *outMaxChainDepth = std::max(1, static_cast<int>(path.size()) / 3);
        return true;
    }
    return false;
}

std::string rayResultToJson(const RayResult& ray) {
    std::ostringstream oss;
    oss << "{\"ok\":" << (ray.isClear ? "true" : "false")
        << ",\"blk\":" << ray.blockerArrowId
        << ",\"hx\":" << ray.hitCellX
        << ",\"hy\":" << ray.hitCellY
        << ",\"bo\":" << (ray.blockedByObstacle ? "true" : "false")
        << ",\"dir\":\"" << dirChar(ray.exitDir) << "\""
        << ",\"abs\":" << (ray.absorbedByPortal ? "true" : "false")
        << ",\"hpc\":" << (ray.hasPortalCell ? "true" : "false")
        << ",\"px\":" << ray.portalX
        << ",\"py\":" << ray.portalY
        << ",\"wp\":[";
    for (size_t i = 0; i < ray.waypoints.size(); ++i) {
        if (i) oss << ",";
        oss << "[" << ray.waypoints[i].x << "," << ray.waypoints[i].y << "," << ray.waypoints[i].kind << "]";
    }
    oss << "],\"tch\":[";
    for (size_t i = 0; i < ray.touched.size(); ++i) {
        if (i) oss << ",";
        oss << "{\"x\":" << ray.touched[i].x << ",\"y\":" << ray.touched[i].y << ",\"t\":\"" << jsonEscape(ray.touched[i].type) << "\"}";
    }
    oss << "],\"ev\":[";
    for (size_t i = 0; i < ray.events.size(); ++i) {
        if (i) oss << ",";
        oss << "{\"x\":" << ray.events[i].x << ",\"y\":" << ray.events[i].y << ",\"g\":\"" << jsonEscape(ray.events[i].tag) << "\"}";
    }
    oss << "]}";
    return oss.str();
}

std::string boardStateToJson(const BoardState& state) {
    std::ostringstream oss;
    oss << "{\"cols\":" << state.cols << ",\"rows\":" << state.rows
        << ",\"mc\":" << state.moveCount
        << ",\"pf\":" << (state.phaseFlipped ? "true" : "false")
        << ",\"kc\":" << state.keysCollected
        << ",\"obs\":[";
    for (size_t i = 0; i < state.obs.size(); ++i) {
        if (i) oss << ",";
        const auto& o = state.obs[i];
        oss << "{\"x\":" << o.x << ",\"y\":" << o.y << ",\"t\":\"" << jsonEscape(o.type) << "\"";
        if (o.pair != 0) oss << ",\"p\":" << o.pair;
        if (o.state != 0) oss << ",\"s\":" << o.state;
        oss << "}";
    }
    oss << "]}";
    return oss.str();
}

std::string levelSpecToJson(const LevelSpec& lvl, bool /*pretty*/) {
    std::ostringstream oss;
    oss << "{\"id\":" << lvl.id
        << ",\"cols\":" << lvl.cols
        << ",\"rows\":" << lvl.rows
        << ",\"shape\":\"" << jsonEscape(lvl.shape) << "\"";
    if (!lvl.title.empty()) oss << ",\"title\":\"" << jsonEscape(lvl.title) << "\"";
    if (!lvl.tier.empty()) oss << ",\"tier\":\"" << jsonEscape(lvl.tier) << "\"";
    if (lvl.nativeHard) oss << ",\"nativeHard\":true";
    if (lvl.milestone) oss << ",\"milestone\":true";
    oss << ",\"depth\":" << lvl.depth;
    if (!lvl.unlocks.empty()) {
        oss << ",\"unlocks\":[";
        for (size_t i = 0; i < lvl.unlocks.size(); ++i) {
            if (i) oss << ",";
            oss << "\"" << jsonEscape(lvl.unlocks[i]) << "\"";
        }
        oss << "]";
    }
    oss << ",\"arrows\":[";
    for (size_t i = 0; i < lvl.arrows.size(); ++i) {
        if (i) oss << ",";
        const auto& a = lvl.arrows[i];
        oss << "{\"id\":" << a.id << ",\"c\":[";
        for (size_t j = 0; j < a.cells.size(); ++j) {
            if (j) oss << ",";
            oss << "[" << a.cells[j].x << "," << a.cells[j].y << "]";
        }
        oss << "],\"d\":\"" << dirChar(a.dir) << "\"}";
    }
    oss << "]";
    if (!lvl.obs.empty()) {
        oss << ",\"obs\":[";
        for (size_t i = 0; i < lvl.obs.size(); ++i) {
            if (i) oss << ",";
            const auto& o = lvl.obs[i];
            oss << "{\"x\":" << o.x << ",\"y\":" << o.y << ",\"t\":\"" << jsonEscape(o.type) << "\"";
            if (o.pair != 0) oss << ",\"p\":" << o.pair;
            if (o.state != 0) oss << ",\"s\":" << o.state;
            oss << "}";
        }
        oss << "]";
    }
    oss << "}";
    return oss.str();
}

} // namespace wayline
