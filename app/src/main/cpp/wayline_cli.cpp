#include "wayline_engine.h"
#include "wayline_generator.h"

#include <chrono>
#include <fstream>
#include <iostream>
#include <map>
#include <set>
#include <sstream>
#include <string>
#include <vector>

using namespace wayline;

static bool verifySolutionReplay(const LevelSpec& lvl, const std::vector<int>& sol) {
    BoardState st;
    st.cols = lvl.cols;
    st.rows = lvl.rows;
    st.arrows = lvl.arrows;
    st.obs = lvl.obs;
    for (int id : sol) {
        bool found = false;
        for (const auto& a : st.arrows) {
            if (a.id == id) {
                RayResult r = checkExitRay(a, st);
                if (!r.isClear) return false;
                applyExit(id, r, st);
                found = true;
                break;
            }
        }
        if (!found) return false;
    }
    return st.arrows.empty();
}

static int runUnitTests() {
    std::cout << "Running C++ 39-obstacle engine unit tests...\n";
    int passed = 0;

    auto assertTrue = [&](bool cond, const char* name) {
        if (!cond) {
            std::cerr << "FAIL: " << name << "\n";
            std::exit(1);
        }
        passed++;
    };

    // 1. Slash & Backslash mirrors
    {
        BoardState s{5, 5, {{{1, {{0, 2}, {1, 2}}, Dir::RIGHT}}}, {{3, 2, "/", 0, 0}}, 0, false, 0};
        auto r = checkExitRay(s.arrows[0], s);
        assertTrue(r.isClear && r.exitDir == Dir::UP, "slash_mirror_R_to_U");
    }
    {
        BoardState s{5, 5, {{{1, {{0, 2}, {1, 2}}, Dir::RIGHT}}}, {{3, 2, "\\", 0, 0}}, 0, false, 0};
        auto r = checkExitRay(s.arrows[0], s);
        assertTrue(r.isClear && r.exitDir == Dir::DOWN, "backslash_mirror_R_to_D");
    }
    // 2. Flip mirror MD flips after pass
    {
        BoardState s{6, 6, {{{1, {{0, 2}, {1, 2}}, Dir::RIGHT}}}, {{3, 2, "MD", 0, 0}}, 0, false, 0};
        auto r1 = checkExitRay(s.arrows[0], s);
        assertTrue(r1.isClear && r1.exitDir == Dir::UP, "flip_mirror_first_U");
        applyExit(1, r1, s);
        assertTrue(s.obs[0].state == 1, "flip_mirror_toggled_state");
        Arrow a2{2, {{0, 2}, {1, 2}}, Dir::RIGHT};
        s.arrows.push_back(a2);
        auto r2 = checkExitRay(a2, s);
        assertTrue(r2.isClear && r2.exitDir == Dir::DOWN, "flip_mirror_second_D");
    }
    // 3. Spin mirror CM rotates with moveCount
    {
        BoardState s{6, 6, {{{1, {{0, 2}, {1, 2}}, Dir::RIGHT}}}, {{3, 2, "CM", 0, 0}}, 0, false, 0};
        assertTrue(checkExitRay(s.arrows[0], s).exitDir == Dir::UP, "spin_mirror_even_U");
        s.moveCount = 1;
        assertTrue(checkExitRay(s.arrows[0], s).exitDir == Dir::DOWN, "spin_mirror_odd_D");
    }
    // 4. Vanes VN / VW / PM / SL
    {
        BoardState s{6, 6, {{{1, {{0, 2}, {1, 2}}, Dir::RIGHT}}}, {{2, 2, "VN", 0, 0}}, 0, false, 0};
        assertTrue(checkExitRay(s.arrows[0], s).exitDir == Dir::DOWN, "vane_cw");
        s.obs[0].type = "VW";
        assertTrue(checkExitRay(s.arrows[0], s).exitDir == Dir::UP, "vane_ccw");
        s.obs[0].type = "PM";
        assertTrue(checkExitRay(s.arrows[0], s).exitDir == Dir::RIGHT, "oneway_mirror_R_pass");
        BoardState su{6, 6, {{{1, {{2, 4}, {2, 3}}, Dir::UP}}}, {{2, 2, "PM", 0, 0}}, 0, false, 0};
        assertTrue(checkExitRay(su.arrows[0], su).exitDir == Dir::RIGHT, "oneway_mirror_U_to_R");
        BoardState sl{6, 6, {{1, {{0, 2}, {1, 2}}, Dir::RIGHT}, {2, {{3, 2}, {4, 2}}, Dir::RIGHT}}, {{2, 2, "SL", 0, 0}}, 0, false, 0};
        assertTrue(checkExitRay(sl.arrows[0], sl).isClear, "sidestep_lens_avoids_blocker");
    }
    // 5. Void Hole, Sealing Sink SP, Awakening Vortex VS, Gravity BH, Bomb BM, Magnet MG
    {
        BoardState s{6, 6, {{1, {{0, 2}, {1, 2}}, Dir::RIGHT}, {2, {{4, 1}, {4, 2}}, Dir::DOWN}}, {{2, 2, "SP", 0, 0}}, 0, false, 0};
        auto r = checkExitRay(s.arrows[0], s);
        assertTrue(r.isClear && r.absorbedByPortal, "sealing_sink_absorbs_once");
        applyExit(1, r, s);
        assertTrue(s.obs[0].type == "ST", "sealing_sink_becomes_stone");

        BoardState vs{6, 6, {{1, {{0, 2}, {1, 2}}, Dir::RIGHT}}, {{2, 2, "VS", 0, 0}}, 0, false, 0};
        assertTrue(!checkExitRay(vs.arrows[0], vs).isClear, "awakening_vortex_closed_turn0");
        vs.moveCount = 1;
        assertTrue(checkExitRay(vs.arrows[0], vs).isClear, "awakening_vortex_open_turn1");

        BoardState bm{6, 6, {{1, {{0, 2}, {1, 2}}, Dir::RIGHT}}, {{2, 2, "BM", 0, 0}, {3, 2, "ST", 0, 0}, {2, 3, "LK", 0, 0}}, 0, false, 0};
        auto rb = checkExitRay(bm.arrows[0], bm);
        applyExit(1, rb, bm);
        assertTrue(bm.obs.empty(), "bomb_clears_3x3_barriers");

        BoardState bh{6, 6, {{1, {{0, 2}, {1, 2}}, Dir::RIGHT}}, {{2, 2, "BH", 0, 0}, {2, 3, "IC", 0, 0}}, 0, false, 0};
        auto rbh = checkExitRay(bh.arrows[0], bh);
        applyExit(1, rbh, bh);
        assertTrue(bh.obs.size() == 1 && bh.obs[0].type == "BH", "blackhole_melts_adj_ice");

        BoardState mg{8, 8, {{1, {{0, 2}, {1, 2}}, Dir::RIGHT}}, {{3, 2, "MG", 0, 0}}, 0, false, 0};
        assertTrue(checkExitRay(mg.arrows[0], mg).absorbedByPortal, "magnet_absorbs_within_3");
        BoardState mgFar{8, 8, {{1, {{0, 2}, {1, 2}}, Dir::RIGHT}}, {{6, 2, "MG", 0, 0}}, 0, false, 0};
        assertTrue(!checkExitRay(mgFar.arrows[0], mgFar).absorbedByPortal, "magnet_ignores_beyond_3");
    }
    // 6. Wormholes WH / WB / RW
    {
        BoardState s{7, 7, {{1, {{0, 2}, {1, 2}}, Dir::RIGHT}}, {{2, 2, "WH", 1, 0}, {4, 5, "WH", 1, 0}}, 0, false, 0};
        assertTrue(checkExitRay(s.arrows[0], s).exitDir == Dir::RIGHT, "wh_preserves_dir");
        s.obs[0].type = "WB"; s.obs[1].type = "WB";
        assertTrue(checkExitRay(s.arrows[0], s).exitDir == Dir::DOWN, "wb_rotates_cw");
        s.obs[0].type = "RW"; s.obs[1].type = "RW";
        assertTrue(checkExitRay(s.arrows[0], s).exitDir == Dir::LEFT, "rw_reverses_180");
    }
    // 7. Gates OG/OL/OU/OD, Glass CG, Ice IC, Seals CR/DL, Switch SW/BG/BR, Key KY/LK, Pulse TM
    {
        BoardState s{6, 6, {{1, {{0, 2}, {1, 2}}, Dir::RIGHT}}, {{2, 2, "OG", 0, 0}}, 0, false, 0};
        assertTrue(checkExitRay(s.arrows[0], s).isClear, "gate_R_allows_R");
        s.obs[0].type = "OL";
        assertTrue(!checkExitRay(s.arrows[0], s).isClear, "gate_L_blocks_R");

        BoardState sw{6, 6, {{1, {{0, 2}, {1, 2}}, Dir::RIGHT}, {2, {{0, 4}, {1, 4}}, Dir::RIGHT}}, {{2, 2, "SW", 0, 0}, {3, 4, "BR", 0, 0}}, 0, false, 0};
        assertTrue(!checkExitRay(sw.arrows[1], sw).isClear, "br_blocked_initially");
        auto rsw = checkExitRay(sw.arrows[0], sw);
        applyExit(1, rsw, sw);
        assertTrue(sw.phaseFlipped && checkExitRay(sw.arrows[0], sw).isClear, "sw_opens_br");

        BoardState ky{6, 6, {{1, {{0, 2}, {1, 2}}, Dir::RIGHT}, {2, {{0, 4}, {1, 4}}, Dir::RIGHT}}, {{2, 2, "KY", 0, 0}, {3, 4, "LK", 0, 0}}, 0, false, 0};
        assertTrue(!checkExitRay(ky.arrows[1], ky).isClear, "lk_locked_initially");
        applyExit(1, checkExitRay(ky.arrows[0], ky), ky);
        assertTrue(ky.keysCollected == 1 && checkExitRay(ky.arrows[0], ky).isClear, "ky_unlocks_lk");

        BoardState cr{6, 6, {{1, {{0, 0}, {1, 0}}, Dir::RIGHT}, {2, {{0, 2}, {1, 2}}, Dir::RIGHT}}, {{2, 2, "CR", 0, 2}}, 0, false, 0};
        assertTrue(!checkExitRay(cr.arrows[1], cr).isClear, "cr2_blocks_initially");
        applyExit(1, checkExitRay(cr.arrows[0], cr), cr);
        assertTrue(cr.obs.size() == 1 && cr.obs[0].state == 1, "cr2_decrements_to_1");
        cr.moveCount++;
        applyExit(99, RayResult{}, cr); // noop
        // Manually trigger a second exit
        cr.arrows.push_back({3, {{0, 4}, {1, 4}}, Dir::RIGHT});
        applyExit(3, checkExitRay(cr.arrows.back(), cr), cr);
        assertTrue(cr.obs.empty(), "cr2_opens_after_2");
    }
    // 8. Conveyors FR/FL/FU/FD & Turntable TR
    {
        BoardState tr{6, 6, {{1, {{0, 2}, {1, 2}}, Dir::RIGHT}}, {{2, 2, "TR", 0, 0}}, 0, false, 0};
        auto r1 = checkExitRay(tr.arrows[0], tr);
        assertTrue(r1.exitDir == Dir::RIGHT, "tr_state0_R");
        applyExit(1, r1, tr);
        assertTrue(tr.obs[0].state == 1, "tr_rotates_to_1");
        tr.arrows.push_back({2, {{0, 2}, {1, 2}}, Dir::RIGHT});
        assertTrue(checkExitRay(tr.arrows[0], tr).exitDir == Dir::DOWN, "tr_state1_D");
    }
    // 9. Ghost Veil SZ & Hyper Bridge FX
    {
        BoardState sz{6, 6, {{1, {{0, 2}, {1, 2}}, Dir::RIGHT}, {2, {{4, 1}, {4, 2}}, Dir::DOWN}}, {{2, 2, "SZ", 0, 0}}, 0, false, 0};
        assertTrue(checkExitRay(sz.arrows[0], sz).isClear, "ghost_veil_phases_1_arrow");

        BoardState fx{6, 6, {{1, {{0, 2}, {1, 2}}, Dir::RIGHT}}, {{2, 2, "FX", 0, 0}, {3, 2, "ST", 0, 0}}, 0, false, 0};
        assertTrue(checkExitRay(fx.arrows[0], fx).isClear, "hyper_bridge_leaps_stone");
    }

    // 10. All 39 obstacles unlocked within Lv 1..50
    {
        std::set<std::string> seen;
        for (int lv = 1; lv <= 50; ++lv) {
            for (const auto& u : unlocksForLevel(lv)) seen.insert(u);
        }
        assertTrue(seen.size() == 39, "all_39_obstacles_unlock_by_lv50");
    }

    std::cout << "PASS: " << passed << " C++ engine unit assertions passed!\n";
    return 0;
}

int main(int argc, char** argv) {
    bool testOnly = false;
    std::string outPath = "app/src/main/assets/levels.json";
    int totalLevels = 1000;
    int totalDailies = 60;

    for (int i = 1; i < argc; ++i) {
        std::string arg = argv[i];
        if (arg == "--test") testOnly = true;
        else if (arg == "--out" && i + 1 < argc) outPath = argv[++i];
        else if (arg == "--count" && i + 1 < argc) totalLevels = std::stoi(argv[++i]);
    }

    runUnitTests();
    if (testOnly) return 0;

    auto t0 = std::chrono::steady_clock::now();
    std::cout << "Generating " << totalLevels << " sculpted swarm levels + " << totalDailies << " daily challenges in C++20...\n";

    std::ofstream out(outPath);
    if (!out) {
        std::cerr << "ERROR: cannot open " << outPath << "\n";
        return 1;
    }

    out << "{\"version\":4,\"totalObstacles\":" << allObstaclesCatalog().size() << ",\"levels\":[";

    int minArrows = 100000, maxArrows = 0;
    int minCols = 100000, maxCols = 0;
    int maxDepth = 0, maxArrowLen = 0;
    long long totalCells = 0;
    std::map<std::string, int> obsCounts;
    std::set<std::string> unlockedBy50;
    int nativeHardCount = 0;

    for (int lv = 1; lv <= totalLevels; ++lv) {
        LevelSpec spec = generateLevel(lv);
        if (spec.arrows.empty()) {
            std::cerr << "ERROR: Level " << lv << " generated empty!\n";
            return 2;
        }
        BoardState bs{spec.cols, spec.rows, spec.arrows, spec.obs, 0, false, 0};
        std::vector<int> sol;
        int depth = 0;
        if (!verifySolvable(bs, &sol, &depth) || !verifySolutionReplay(spec, sol)) {
            std::cerr << "ERROR: Level " << lv << " failed exact C++ forward replay verification!\n";
            return 3;
        }
        spec.depth = std::max(spec.depth, depth);

        if (lv <= 50) {
            for (const auto& u : unlocksForLevel(lv)) {
                bool present = false;
                for (const auto& o : spec.obs) if (o.type == u) present = true;
                if (!present) {
                    std::cerr << "ERROR: Level " << lv << " missing newly unlocked obstacle " << u << "\n";
                    return 4;
                }
                unlockedBy50.insert(u);
            }
        }

        if (spec.nativeHard) nativeHardCount++;
        minArrows = std::min<int>(minArrows, spec.arrows.size());
        maxArrows = std::max<int>(maxArrows, spec.arrows.size());
        minCols = std::min(minCols, spec.cols);
        maxCols = std::max(maxCols, spec.cols);
        maxDepth = std::max(maxDepth, spec.depth);
        for (const auto& a : spec.arrows) {
            totalCells += static_cast<long long>(a.cells.size());
            maxArrowLen = std::max<int>(maxArrowLen, a.cells.size());
        }
        for (const auto& o : spec.obs) obsCounts[o.type]++;

        if (lv > 1) out << ",";
        out << levelSpecToJson(spec);

        if (lv % 100 == 0 || lv == 50) {
            std::cout << "  ...verified lv " << lv << "/" << totalLevels
                      << " (grid=" << spec.cols << "x" << spec.rows
                      << ", arrows=" << spec.arrows.size()
                      << ", obs=" << spec.obs.size()
                      << ", depth=" << spec.depth << ")" << std::endl;
        }
    }

    out << "],\"dailies\":[";
    for (int d = 0; d < totalDailies; ++d) {
        LevelSpec spec = generateDailyLevel(d);
        BoardState bs{spec.cols, spec.rows, spec.arrows, spec.obs, 0, false, 0};
        std::vector<int> sol;
        if (!verifySolvable(bs, &sol, nullptr) || !verifySolutionReplay(spec, sol)) {
            std::cerr << "ERROR: Daily " << d << " failed verification!\n";
            return 5;
        }
        if (d > 0) out << ",";
        out << levelSpecToJson(spec);
    }
    out << "]}\n";
    out.close();

    auto t1 = std::chrono::steady_clock::now();
    double sec = std::chrono::duration<double>(t1 - t0).count();

    std::cout << "\n=== GENERATION & VERIFICATION COMPLETE ===\n";
    std::cout << "Time: " << sec << "s\n";
    std::cout << "Levels verified: " << totalLevels << " (100% forward-replay solvable!)\n";
    std::cout << "Dailies verified: " << totalDailies << "\n";
    std::cout << "Native C++ hard levels (501+): " << nativeHardCount << "\n";
    std::cout << "Unlocked obstacles by Lv 50: " << unlockedBy50.size() << "/39\n";
    std::cout << "Grid sizes: " << minCols << "x" << minCols << " .. " << maxCols << "x" << maxCols << "\n";
    std::cout << "Arrow counts: " << minArrows << " .. " << maxArrows << "\n";
    std::cout << "Max arrow length: " << maxArrowLen << " cells\n";
    std::cout << "Total arrow cells: " << totalCells << "\n";
    std::cout << "Max peel depth: " << maxDepth << "\n";
    std::cout << "Distinct obstacle types appearing in campaign: " << obsCounts.size() << "\n";
    for (const auto& [k, v] : obsCounts) {
        std::cout << "  " << k << ": " << v << "\n";
    }
    return 0;
}
