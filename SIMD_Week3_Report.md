# PanamaMatrix — Week 3 SIMD Optimization & Benchmarking Report

**Week 3 Duration:** 24 December – 30 December 2026  
**Module Owner:** Vaibhava (Java Vector API, SIMD Optimization & Performance Benchmarking)  
**Branch:** `feature/vaibhava-simd` (Week 2 commit `c7e8443`; Week 1 commit `aa017fe` preserved)  
**Package:** `com.panamamatrix.performance`  
**Environment:** Java `21.0.4` (LTS), `jdk.incubator.vector@21.0.4`, Windows 11 (`amd64`), Intel Core i7-8650U (4 cores / 8 logical processors)  
**Vector Species:** `FloatVector.SPECIES_256` (256-bit, 8 `float` lanes) — matches `FloatVector.SPECIES_PREFERRED` (`Species[float, 8, S_256_BIT]`)

---

## 1. Week 3 Objectives

1. Inspect the latest GitHub `origin/main` team updates and Week 1–2 Pull Request status.
2. Assess feasibility of safe Java 21 FFM `MemorySegment` zero-copy SIMD integration with `OffHeapMemoryManager`.
3. Implement measurable Week 3 SIMD optimizations using `FloatVector.SPECIES_256` while preserving all Week 1 and Week 2 APIs and tests.
4. Add direct side-by-side comparison against `com.panamamatrix.finance.MonteCarlo` and `BlackScholes`.
5. Measure **both** kernel-only (pre-generated `z[]`) and end-to-end (including RNG) performance across `10,000`, `100,000`, `1,000,003`, and `5,000,003` elements in default Java 21 and `-XX:-UseSuperWord`.
6. Verify numerical accuracy, variance reduction, chunk boundaries, edge cases, and determinism.
7. Keep all changes strictly within assigned ownership (`performance/`, `test/.../performance/`, and this report) — no edits to teammates' files or `pom.xml`.

---

## 2. Existing Architecture & Latest `origin/main` Inspection

Latest remote state inspected via `git fetch origin` and `gh pr list`:

- **`origin/main` (`c4775a9`)** — 10 commits ahead of Week 2 sync point `ca33e69`:
  - **PR #9 (Prachi, MERGED):** Added `OptionGreeks.java` (finite-difference `calculateDelta`, `calculateGamma` using `BlackScholes`), `Integration/EngineIntegration.java`, and `Integration/PricingIntegration.java`.
  - **Prasad (`memory/`):** `OffHeapMemoryManager.java` had formatting-only brace changes; `MemorySegment memory` remains `private` with no getter.
  - **`EngineIntegration.java`:** Explicitly prints `"SIMD module integration is handled separately."` — ready to wire `OptimizedVectorPricingEngine` via `PricingCalculator` once merged.
- **PR #10 (Vighneshwara, OPEN):** `feature/vighneshwara-integration` (`126fc16`). Not merged.
- **Week 1–2 PR status:** **No PR is currently open** for `aa017fe` and `c7e8443` (PR #2 and PR #4 merged earlier pre-Week-1 baselines). Neither `aa017fe` nor `c7e8443` is in `origin/main` yet.
- **Compatibility bug noted in teammates' files (not modified):**
  - `PricingIntegration.java` and `test/java/com/panamamatrix/finance/PricingValidationTest.java` both write `PricingCalculator calculator = new MonteCarlo();`, but `MonteCarlo` still does not declare `implements PricingCalculator` and its `calculateCallPrice` method is `static`.
  - Folder `src/main/java/com/panamamatrix/Integration/` is capitalized while declaring `package com.panamamatrix.integration;`.

### Off-Heap `MemorySegment` Feasibility Verdict
Direct zero-copy `FloatVector.fromMemorySegment(...)` integration with `OffHeapMemoryManager` is **not currently feasible** without editing Prasad's file, because:
1. `OffHeapMemoryManager.memory` is `private` with no read-only accessor (`getMemorySegment()`).
2. In Java 21, `java.lang.foreign` is a preview API requiring `--enable-preview` at compile and run time (adding it directly to `com.panamamatrix.performance` would force `--enable-preview` on all SIMD callers).

Therefore, **no false zero-copy off-heap claim is made**. Instead, Week 3 implements safe, cache-friendly, reusable-buffer array-based SIMD optimizations (`float[16_384]`, 64 KB buffer).

---

## 3. Changes Implemented (Week 3 Files Only)

All Week 1 and Week 2 files (`ScalarBenchmark`, `VectorBenchmark`, `VectorizationDemo`, `VectorPricingEngine`, `Week2BenchmarkRunner`, `VectorBenchmarkTest`, `VectorPricingEngineTest`, `SIMD_Research.md`, `SIMD_Performance_Report.md`) remain logically untouched.

| File | Status | Purpose |
|---|---|---|
| `src/main/java/com/panamamatrix/performance/OptimizedVectorPricingEngine.java` | New | Implements `PricingCalculator`. Adds 4-way unrolled reductions (`sumUnrolled`, `sumDoubleUnrolled`), 2-way unrolled pricing kernel (`priceVectorUnrolled`), antithetic variates (`priceVectorAntithetic`, `priceScalarAntithetic`, chunked `calculateCallPrice`), single-buffer Chan's parallel variance stats (`calculateCallPriceWithStats`, `calculateCallPriceStandardWithStats`), and finite-parameter validation (`NaN`/`Infinity` rejected). |
| `src/main/java/com/panamamatrix/performance/Week3BenchmarkRunner.java` | New | Benchmarks reductions (Scalar vs W2 vs W3), pricing kernels (identical pre-generated `z[]`), and end-to-end pricing (including RNG: `finance.MonteCarlo`, W2 `VectorPricingEngine`, W3 standard, W3 antithetic) across `10k`, `100k`, `1,000,003`, and `5,000,003` elements. |
| `src/test/java/com/panamamatrix/performance/Week3VectorOptimizationTest.java` | New | 82 standalone verification tests covering mod-8 and mod-32 tail boundaries, chunk sizes `1..1000`, determinism across JIT tiers and steady state, antithetic variance reduction, deep-ITM low-vol variance stability, `simulations=1`, negative rate, `NaN`/`Infinity`, and direct `finance.MonteCarlo` & `BlackScholes` comparison. |
| `SIMD_Week3_Report.md` | New | This Week 3 report. |

---

## 4. SIMD Optimization Details

1. **4-Way Unrolled Reductions (`sumUnrolled`, `sumDoubleUnrolled`)**
   - Uses 4 independent `FloatVector.SPECIES_256` accumulators (`s0`, `s1`, `s2`, `s3`), processing **32 floats per loop iteration** before finishing the `8`-float vector tail and `0..7` scalar tail.
   - Breaks the single-accumulator loop-carried floating-point addition dependency chain, hiding AVX2 `vaddps` latency.
   - `sumDoubleUnrolled` flushes lanes into a `double` accumulator every `2,048` floats to prevent summation drift.
2. **2-Way Unrolled Pricing Kernel (`priceVectorUnrolled`)**
   - Processes 16 floats per iteration with 2 accumulators (`sum0`, `sum1`) to test instruction-level parallelism on `VectorOperators.EXP`.
   - **Measured finding:** Actually **slower** than Week 2's 1-way `EXP` loop (`0.70× – 0.87×`) due to AVX2 YMM register spilling (see Section 9).
3. **Antithetic Variates + SIMD (`priceVectorAntithetic`, default `calculateCallPrice`)**
   - Loads each `vz` vector once, computes both `vDrift + vDiffusion * vz` and `vDrift - vDiffusion * vz` inside registers, and averages the two payoffs `0.5 * (payoffPos + payoffNeg)`.
   - **Cuts RNG calls and memory reads in half** while **reducing Monte Carlo variance** (29.4% smaller standard error at 1M ATM simulations — equivalent to ~2× as many standard draws).
4. **Chan's Numerically Stable Variance (`OnlineVariance`) + Zero Extra `payoffBuffer`**
   - Replaces Week 2's one-pass `sumSq - sum²/n` formula (vulnerable to catastrophic cancellation on high-mean / low-variance options) with Chan's parallel chunk merge in `double`.
   - Eliminates Week 2's extra `64 KB` `payoffBuffer` allocation (recomputing inside the L1/L2-resident `zBuffer`).
5. **Strict Finite-Parameter Validation**
   - Pricing methods check `Double.isFinite(...)` to reject `NaN` and `±Infinity` in `S`, `K`, `r`, `sigma`, and `T`.

---

## 5. Benchmark Methodology

- **Sizes tested:** `10,000` (L2 cache), `100,000` (L3 cache), `1,000,003` (mod 8 = 3, mod 32 = 3), and `5,000,003` (~20 MB array, exceeds L3 cache).
- **Pre-warming:** Global `prewarmVectorPricing` (60 × 16,384 draws) runs before `10,000`-element timing to eliminate Week 2's cold-start `VectorOperators.EXP` anomaly.
- **Identical inputs:** All kernel-only pricing comparisons evaluate the exact same pre-generated `float[] z` (and `zHalf` for antithetic = same total simulated paths).
- **Timing discipline:** `5` alternating timed rounds per measurement; reports **median** (plus mean for pricing kernel), throughput (`M/s` or `Msims/s`), pre-timing correctness verification, and `blackhole` checksum (`88209777705.8634`).
- **Two JVM modes:** Default Java `21.0.4` and diagnostic `-XX:-UseSuperWord`.
- **JMH note:** Not added because `pom.xml` is an incomplete shared XML fragment and must not be modified without team approval.

---

## 6. Actual Benchmark Results — Default Java 21 (C2 Auto-Vectorization ON)

Pre-timing correctness check: `PASS (|W3-sf|=4.50e-08, |W3Anti-sAnti|=2.23e-07, |W3-W2|=0.00e+00)`

### A. Reductions (Kernel-Only)
| Size | Op | Scalar (ms) | W2 Vector (ms) | W2 / S | W3 4-Way (ms) | W3 / S | W3 / W2 | W3 Throughput |
|---:|---|---:|---:|---:|---:|---:|---:|---:|
| 10,000 | `sum` | 0.0258 | 0.0033 | 7.86× | **0.0012** | **21.70×** | **2.76×** | 8,406.9 M/s |
| 10,000 | `sumDouble` | 0.0220 | 0.0028 | 7.77× | 0.1322* | 0.17×* | 0.02×* | 75.6 M/s* |
| 100,000 | `sum` | 0.2058 | 0.0259 | 7.94× | **0.0167** | **12.33×** | **1.55×** | 5,991.0 M/s |
| 100,000 | `sumDouble` | 0.1982 | 0.0251 | 7.88× | **0.0115** | **17.31×** | **2.20×** | 8,732.4 M/s |
| 1,000,003 | `sum` | 3.4618 | 0.4428 | 7.82× | **0.2552** | **13.57×** | **1.74×** | 3,919.0 M/s |
| 1,000,003 | `sumDouble` | 1.9253 | 0.2359 | 8.16× | **0.1204** | **15.99×** | **1.96×** | 8,306.6 M/s |
| 5,000,003 | `sum` | 9.5566 | 1.7841 | 5.36× | 1.7609 | 5.43× | 1.01× | 2,839.5 M/s |
| 5,000,003 | `sumDouble` | 11.6041 | 1.9910 | 5.83× | 1.9094 | 6.08× | 1.04× | 2,618.6 M/s |

*\*Cold-start artifact: `prewarmVectorPricing` did not pre-warm `sumDoubleUnrolled`. Once warmed at `100k` and `1M`, `sumDoubleUnrolled` reached `8.3–8.7 billion floats/sec`.*

### B. Pricing Kernel-Only (Identical Pre-Generated `z[]`, Excludes RNG)
| Size | `scalarF` (ms) | `scalarD` (ms) | W2 1-Way (ms) | W3 2-Way (ms) | W3 / `sf` | W3 / `sd` | W3 / W2 | Antithetic Vec (ms) | Anti / `scalarA` | Anti / `sf` | Anti Throughput |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 10,000 | 0.3407 | 0.2600 | 0.0188 | 0.0224 | 15.22× | 11.62× | 0.84× | **0.0153** | 16.48× | 22.26× | 653.4 Msims/s |
| 100,000 | 2.3862 | 1.7205 | **0.1084** | 0.1515 | 15.75× | 11.35× | 0.72× | 0.2067 | 9.89× | 11.55× | 483.9 Msims/s |
| 1,000,003 | 23.7244 | 18.3790 | **1.1683** | 1.6798 | 14.12× | 10.94× | 0.70× | 2.0313 | 8.64× | 11.68× | 492.3 Msims/s |
| 5,000,003 | 133.7362 | 91.7391 | **7.4416** | 8.5804 | 15.59× | 10.69× | 0.87× | 9.5845 | 9.21× | 13.95× | 521.7 Msims/s |

### C. End-to-End Pricing (Includes `Random.nextGaussian()` RNG!)
| Size | `finance.MonteCarlo` (ms) | W2 (ms) | W2 vs MC | W3 Std (ms) | W3 Std vs MC | W3 Antithetic (ms) | W3Anti vs MC | W3Anti vs W2 |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 10,000 | 1.640 | 1.750 | 0.94× | 1.702 | 0.96× | **0.993** | **1.65×** | **1.76×** |
| 100,000 | 10.147 | 8.462 | 1.20× | 7.913 | 1.28× | **4.868** | **2.08×** | **1.74×** |
| 1,000,003 | 112.652 | 82.688 | 1.36× | 77.611 | 1.45× | **38.829** | **2.90×** | **2.13×** |
| 5,000,003 | *skipped* | 458.517 | — | 488.851 | — | **277.221** | — | **1.65×** |

---

## 7. Actual Benchmark Results — Diagnostic `-XX:-UseSuperWord`

| Size | `sum` W3 / S (W3 / W2) | `sumDouble` W3 / S (W3 / W2) | Kernel W3 / `sf` (W3 / W2) | Kernel Anti / `sf` (Msims/s) | E2E W3Anti (vs MC / vs W2) |
|---:|---:|---:|---:|---:|---:|
| 10,000 | 19.47× (2.31×) | 0.39×* (0.05×*) | 13.09× (0.82×) | 9.89× (235.9) | 0.591 ms (**1.96×** / **1.92×**) |
| 100,000 | 16.96× (2.16×) | 14.94× (1.73×) | 13.98× (0.57×) | 23.71× (901.4) | 5.537 ms (**1.98×** / **1.79×**) |
| 1,000,003 | 16.44× (2.03×) | 15.71× (1.78×) | 11.08× (0.55×) | 16.86× (690.4) | 43.218 ms (**2.34×** / **1.88×**) |
| 5,000,003 | 5.98× (0.99×) | 6.25× (1.23×) | 9.82× (0.81×) | 18.65× (779.6) | 300.467 ms (— / **1.58×**) |

*\*Same first-call warm-up spike on `sumDoubleUnrolled` at `10,000`.*

---

## 8. Numerical Accuracy & Test Results

### Complete Test Suite Summary (Java `21.0.4`)
| Suite | Passed | Failed | Scope |
|---|---:|---:|---|
| `VectorBenchmarkTest` | **168** | **0** | All 46 Week 1 tests + 122 Week 2 array-op tests |
| `VectorPricingEngineTest` | **35** | **0** | Week 2 pricing accuracy, tails, chunking, Black-Scholes CI, validation |
| `Week3VectorOptimizationTest` | **82** | **0** | Week 3 unrolled mod-32 tails, chunk sizes `1..1000`, determinism, antithetic SE, Chan's variance, `NaN`/`Infinity`, `MonteCarlo` & `BlackScholes` comparison |
| **TOTAL** | **285** | **0** | **100% passing** |

### Key Accuracy & Variance Results (`OptimizedVectorPricingEngine.main()`, `1,000,000` ATM sims)
| Engine | Price | 95% CI (`±1.96×SE`) | SE | `\|Price - BS\|` |
|---|---:|---:|---:|---:|
| `BlackScholes` (analytical) | **10.450573** | — | — | `0.000000` |
| `finance.MonteCarlo` | 10.444401 | — | — | `0.006172` |
| Week 2 `VectorPricingEngine` | 10.444402 | `± 0.028848` | `0.014718` | `0.006172` |
| Week 3 Standard | 10.444402 | `± 0.028848` | `0.014718` | `0.006172` |
| **Week 3 Antithetic** | **10.437104** | **`± 0.020381`** | **`0.010398`** | `0.013469` (`1.30 SE`) |

- **Variance reduction verified:** On ATM `200k`, antithetic SE (`0.023272`) < standard SE (`0.032910`) — **29.3% lower**. On ATM `1M`, **29.4% lower SE** (≈2× sample efficiency).
- **High-notional `float` limitation documented:** On `S = 1,000,000, K = 1, σ = 1e-4` (deep-ITM low-vol stress test), Chan's variance stayed completely finite and non-negative (`SE = 0.0211`), while `|MC - BS| = 1.5010` because 32-bit `float` (~7 digits) rounds `$1,051,271` at the `$0.10–$1.50` scale. Use `double`/`DoubleVector` for high-notional pricing.
- **Chunk boundaries (`10,003` sims, `chunkSize = 1, 5, 7, 8, 15, 31, 32, 33, 1000`):** Standard max diff `4.72e-08`, antithetic max diff `1.94e-07`.
- **JIT-tier determinism:** Cold-to-warm first run initially showed a `7.4e-8` difference (Java fallback vs AVX2 SVML `EXP` stub); once warmed up, repeated calls are **bit-identical**.

---

## 9. Performance Observations & Engineering Conclusions

1. **4-way unrolling (`sumUnrolled`, `sumDoubleUnrolled`) is a massive win in cache:** At `10k–1M` floats, unrolling jumped from Week 2's `~7.8×` to **`12.3× – 21.7×` vs scalar** (`1.55× – 2.76×` faster than Week 2, up to **8.7 billion floats/sec**). At `5M` floats (~20 MB), RAM bandwidth caps both W2 and W3 at `~5.4× – 6.1×`.
2. **2-way unrolling `VectorOperators.EXP` HURTS performance (register spilling):** `W3` 2-way `EXP` ran at **`0.70× – 0.87×`** of Week 2's 1-way loop on default Java 21 (`0.55× – 0.82×` with `-XX:-UseSuperWord`). AVX2 provides 16 YMM registers; `EXP`'s scratch registers plus two live loops spill to stack. **Recommendation: keep 1-way loop structure for `EXP` kernels.**
3. **Antithetic variates deliver the biggest real-world end-to-end gain:** On `1M` simulations including `Random.nextGaussian()`, `W3Anti` finishes in **`38.8 ms`** vs `112.7 ms` (`finance.MonteCarlo`) and `82.7 ms` (Week 2) — **`2.90×` faster wall-clock** AND **~2× lower variance** (≈**`5.8×` effective speedup** for equal precision).
4. **Amdahl's Law dominates end-to-end pricing:** At `1M` simulations, `VectorPricingEngine` spends **`~81 ms` in `Random.nextGaussian()`** vs **`~1.17 ms` (< 1.5%) in the SIMD kernel**. Optimizing RNG is now the #1 bottleneck.

---

## 10. Limitations

- **No direct off-heap zero-copy access yet** (`OffHeapMemoryManager.memory` is `private`).
- **32-bit `float` precision** caps accuracy at ~7 digits (demonstrated by the `$1.50` gap on the `$1,000,000` stress test).
- **Single-JVM benchmark (not JMH):** Shared `pom.xml` prevents adding JMH cleanly without team approval.
- **Single-threaded execution:** No multi-core parallelization (`ForkJoinPool` / virtual threads / structured concurrency) yet.
- **First-call warm-up spike on `sumDoubleUnrolled` at `10,000`** (`prewarmVectorPricing` only warmed pricing methods).

---

## 11. Integration Dependencies & Blockers

- **Prasad (`memory/OffHeapMemoryManager.java`):** Expose a read-only `MemorySegment` accessor (and align team JDK target to Java 22 so FFM API doesn't require `--enable-preview`) to unlock zero-copy `FloatVector.fromMemorySegment(...)`.
- **Prasad (`Integration/EngineIntegration.java`):** Can wire `new OptimizedVectorPricingEngine()` into Step 2 via the `PricingCalculator` interface.
- **Prachi (`finance/MonteCarlo.java`):** Still needs `implements PricingCalculator` and an instance method so `PricingIntegration.java` and `PricingValidationTest.java` compile cleanly.
- **Vighneshwara (`nativeinterop/`, PR #10 OPEN):** Coordinate merge with `main` and Week 4 comparison of native C math/RNG vs Vector API.
- **Shared `pom.xml`:** Incomplete XML snippet; needs a full `<project>` wrapper with `--add-modules jdk.incubator.vector`, JUnit 5, and JMH.

---

## 12. Future Optimization Opportunities (Week 4)

1. **Vectorized / fast PRNG:** Replace `java.util.Random.nextGaussian()` (currently >95% of end-to-end runtime!) with a fast batched Box-Muller or Ziggurat generator.
2. **Multi-threaded chunk execution:** Parallelize independent chunks across the 4 CPU cores / 8 threads (each chunk merges cleanly via Chan's `OnlineVariance`!).
3. **`DoubleVector.SPECIES_256` option:** Add a 4-lane `double` path for high-notional options requiring >7-digit precision.
4. **Zero-copy `MemorySegment` adapter:** Once `OffHeapMemoryManager` exposes its segment safely and the team aligns on Java 22.
5. **JMH migration:** Move benchmarks to JMH once `pom.xml` is fixed.

---

## 13. Reproduction Commands (Java 21)

```powershell
# Compile all Week 1, 2, and 3 SIMD classes & tests (clean build folder)
javac --add-modules jdk.incubator.vector -d build\classes `
  src\main\java\com\panamamatrix\finance\OptionParameters.java `
  src\main\java\com\panamamatrix\finance\PricingCalculator.java `
  src\main\java\com\panamamatrix\finance\BlackScholes.java `
  src\main\java\com\panamamatrix\finance\MonteCarlo.java `
  src\main\java\com\panamamatrix\performance\ScalarBenchmark.java `
  src\main\java\com\panamamatrix\performance\VectorBenchmark.java `
  src\main\java\com\panamamatrix\performance\VectorizationDemo.java `
  src\main\java\com\panamamatrix\performance\VectorPricingEngine.java `
  src\main\java\com\panamamatrix\performance\Week2BenchmarkRunner.java `
  src\main\java\com\panamamatrix\performance\OptimizedVectorPricingEngine.java `
  src\main\java\com\panamamatrix\performance\Week3BenchmarkRunner.java `
  src\test\java\com\panamamatrix\performance\VectorBenchmarkTest.java `
  src\test\java\com\panamamatrix\performance\VectorPricingEngineTest.java `
  src\test\java\com\panamamatrix\performance\Week3VectorOptimizationTest.java

# Run all 285 tests (168 + 35 + 82)
java --add-modules jdk.incubator.vector -cp build\classes com.panamamatrix.performance.VectorBenchmarkTest
java --add-modules jdk.incubator.vector -cp build\classes com.panamamatrix.performance.VectorPricingEngineTest
java --add-modules jdk.incubator.vector -cp build\classes com.panamamatrix.performance.Week3VectorOptimizationTest

# Run pricing comparison demo
java --add-modules jdk.incubator.vector -cp build\classes com.panamamatrix.performance.OptimizedVectorPricingEngine

# Run Week 3 benchmarks (default JVM and diagnostic -XX:-UseSuperWord)
java --add-modules jdk.incubator.vector -cp build\classes com.panamamatrix.performance.Week3BenchmarkRunner
java --add-modules jdk.incubator.vector -XX:-UseSuperWord -cp build\classes com.panamamatrix.performance.Week3BenchmarkRunner
```

