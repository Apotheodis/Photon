# Shaderpack × mod-version test matrix

**Rule:** one simulation per mod version (same seed, world, render distance,
settings). All 10 shaderpacks run against that single simulation. Record
pass/fail plus perf/artifact differences per pack. Do not re-run the
simulation just to test another pack. 6 simulations × 10 packs = 60 pack runs.

## Mod versions (one simulation each)
1. 1.20.1 — sim 1
2. 1.21.1 — sim 2
3. 1.21.11 — sim 3 (reference line)
4. 26.1.2 — sim 4
5. 26.2 — sim 5
6. 26.3 — sim 6 (current port baseline)

## The 10 shaderpacks (proposed selection)
1. Solas
2. IterationT
3. Derivative
4. Photon
5. Bliss
6. Reverie
7. Complementary Euphoria Patches
8. E-LITE Make-Up Edit
9. BSL/Lux/Opal/Astralex (combined)
10. Bloop

Excluded this round: Sundial Lite, Lumina Event Horizon/Lite, Etherea,
Rev's Better Shaders.

## Test matrix (rows = packs, columns = versions)
| Shaderpack | 1.20.1 | 1.21.1 | 1.21.11 | 26.1.2 | 26.2 | 26.3 |
|---|---|---|---|---|---|---|
| Solas | TBD | TBD | TBD | TBD | TBD | TBD |
| IterationT | TBD | TBD | TBD | TBD | TBD | TBD |
| Derivative | TBD | TBD | TBD | TBD | TBD | TBD |
| Photon | TBD | TBD | TBD | TBD | TBD | TBD |
| Bliss | TBD | TBD | TBD | TBD | TBD | TBD |
| Reverie | TBD | TBD | TBD | TBD | TBD | TBD |
| Complementary Euphoria Patches | TBD | TBD | TBD | TBD | TBD | TBD |
| E-LITE Make-Up Edit | TBD | TBD | TBD | TBD | TBD | TBD |
| BSL/Lux/Opal/Astralex | TBD | TBD | TBD | TBD | TBD | TBD |
| Bloop | TBD | TBD | TBD | TBD | TBD | TBD |

## Per-run evidence to record (each cell: verdict + data)
- Verdict: GREEN / PARTIAL / BLOCKED
- Start-up time (s), frame time (ms), memory (MB), GPU util
- Artifact diff vs baseline (missing shadows, wrong color, black screen, artifacts)
- Crash/hang/exception lines from log
- Simulation ID + seed used

## Execution notes
- One simulation per version; run all 10 packs inside that simulation.
- The runtime queue/root blocker (CI runner stuck; Xvfb/xkbcomp needs root)
  is the only thing between this matrix and execution.
- Do not re-run a simulation for another pack.