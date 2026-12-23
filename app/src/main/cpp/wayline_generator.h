#pragma once

#include "wayline_types.h"
#include <cstdint>
#include <string>
#include <vector>

namespace wayline {

// Generates a single guaranteed-solvable sculpted swarm level (1..1000+).
// Uses C++20 multi-flow ribbon weaving, architectural symmetry masks,
// and obstacle choreography across all 39 obstacle types.
LevelSpec generateLevel(int levelId, uint64_t seedOffset = 0);

// Generates a daily challenge level (date index 0..59+).
LevelSpec generateDailyLevel(int dailyIndex);

// Returns the obstacle codes newly unlocked on levelId (all 39 unlock across Lv 1..50).
std::vector<std::string> unlocksForLevel(int levelId);

// Generates a fresh custom ultra-hard native C++ swarm level (used by JNI live generator).
LevelSpec generateCustomHardSwarm(uint64_t seed, int difficulty1to5);

} // namespace wayline
