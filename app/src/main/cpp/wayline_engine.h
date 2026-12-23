#pragma once

#include "wayline_types.h"
#include <vector>

namespace wayline {

RayResult checkExitRay(const Arrow& arrow, const BoardState& state);

// Fast zero-hash overload using precomputed flat grids of size cols*rows (-1 = empty).
RayResult checkExitRayFast(
    const Arrow& arrow,
    const BoardState& state,
    const std::vector<int>& occGrid,
    const std::vector<int>& obsGrid
);

// Applies an arrow exit mutation to state in-place using precomputed ray result.
void applyExit(int arrowId, const RayResult& ray, BoardState& state);

// Finds a guaranteed-clear arrow id (prioritizing helpful unlocks/non-destructive moves).
// Returns -1 if no move exists.
int findHintArrowId(const BoardState& state);

// Full state-aware solvability verification.
// If outSolution is non-null, writes a verified winning sequence of arrow IDs.
// If outMaxChainDepth is non-null, writes approximate causal peel depth.
bool verifySolvable(
    const BoardState& initial,
    std::vector<int>* outSolution = nullptr,
    int* outMaxChainDepth = nullptr
);

// Serializes RayResult or LevelSpec to compact JSON string (used by JNI & CLI).
std::string rayResultToJson(const RayResult& ray);
std::string boardStateToJson(const BoardState& state);
std::string levelSpecToJson(const LevelSpec& lvl, bool pretty = false);

} // namespace wayline
