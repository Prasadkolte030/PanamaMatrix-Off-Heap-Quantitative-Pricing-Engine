# PanamaMatrix — Week 2 SIMD Performance & Accuracy Report

**Module Owner:** Vaibhava (SIMD & Java Vector API Development)  
**Branch:** `feature/vaibhava-simd` (synced with `origin/main` at `ca33e69`; Week 1 commit `aa017fe` preserved)  
**Package:** `com.panamamatrix.performance`  
**Environment:** Java `21.0.4` (LTS), `jdk.incubator.vector@21.0.4`, Windows 11 (`amd64`), Intel Core i7-8650U (4 cores / 8 threads)  
**Vector Species:** `FloatVector.SPECIES_256` (256-bit, 8 `float` lanes) — matches `FloatVector.SPECIES_PREFERRED` (`Species[float, 8, S_256_BIT]`)

---

## 1. Executive Summary

Week 2 expanded the Week 1 SIMD baseline (`add`, `multiply`) into a complete suite of vectorized mathematical primitives and a chunked European Call option Monte Carlo pricing engine (`VectorPricingEngine`) implementing the team's `com.panamamatrix.finance.PricingCalculator` interface.

- **All verification tests passed:**
  - `VectorBenchmarkTest`: **168 / 168 passed** (all 46 Week 1 tests preserved + 122 Week 2 tests)
  - `VectorPricingEngineTest`: **35 / 35 passed**
- **Where SIMD delivers dramatic real-world speedups on default Java 21 (C2 auto-vectorization ON):**
  - **Reductions (`sum`, `sumDouble`):** **5.8× – 8.6× faster** across all tested sizes (`10k`, `100k`, `1M`).
  - **Compute-bound option pricing (`VectorPricingEngine.priceVector`):** Once JIT-compiled (`100k` and `1,000,003` simulations), **13.6× – 17.5× faster** than scalar `float` and **10.7× – 12.9× faster** than scalar `double` — reaching **460 – 642 million simulations/sec**!
- **Where simple loops stay roughly equal on default Java 21:**
  - Element-wise memory-bound ops (`add`, `multiply`, `subtract`, `fma`, `max`, `callPayoff`) measure **0.84× – 1.23×** because HotSpot C2 auto-vectorizes simple loops automatically and large arrays hit RAM bandwidth limits.
- **Numerical accuracy:** Across all 8 tested financial scenarios (`50,000` identical draws), `|vectorFloat - scalarFloat|` and `|vectorFloat - scalarDouble|` stayed within **`~10⁻⁹` to `~4×10⁻⁷`** (full ~7-digit `float` accuracy). Against analytical `BlackScholes.calculateCallPrice(...)`, all 4 tested scenarios landed well inside **0.01 – 0.42 standard errors**.

---

## 2. Week 2 Files Changed / Added

All changes stay strictly inside `com.panamamatrix.performance`, its test package, and this report. No edits were made to `finance/`, `memory/`, `Main.java`, `pom.xml`, or Week 1's `VectorizationDemo.java` and `SIMD_Research.md`.

| File | Status | Key Additions |
|---|---|---|
| `src/main/java/com/panamamatrix/performance/ScalarBenchmark.java` | Extended | Kept `add` & `multiply` unchanged. Added `subtract`, `fma` (`Math.fma`), `max`, `sum`, `sumDouble`, and `callPayoff` with null/length validation. |
| `src/main/java/com/panamamatrix/performance/VectorBenchmark.java` | Extended | Kept `add`, `multiply`, and species helpers unchanged. Added `FloatVector.SPECIES_256` versions of `subtract`, `fma` (`va.fma`), `max`, `sum` (`reduceLanes`), `sumDouble` (flushing lanes to `double` every 2,048 floats), and `callPayoff`, all with `loopBound()` + scalar tail loops. |
| `src/main/java/com/panamamatrix/performance/VectorPricingEngine.java` | New | Implements `PricingCalculator`. Provides chunked `calculateCallPrice(...)` (64 KB buffer), `calculateCallPriceWithStats(...)` (standard error & CI), `generateStandardNormals(...)`, `priceVector(...)`, `priceScalar(...)`, and `priceScalarDouble(...)`. |
| `src/main/java/com/panamamatrix/performance/Week2BenchmarkRunner.java` | New | Fair benchmark runner comparing scalar vs. vector for all 8 array ops and 3 pricing paths using pre-generated inputs, lighter warm-up for large arrays, and 5 alternating rounds. |
| `src/test/java/com/panamamatrix/performance/VectorBenchmarkTest.java` | Extended | Preserved all 46 Week 1 tests; added 122 Week 2 tests for arbitrary sizes (`0..1,000,003`), known values, null checks, and mismatch checks. |
| `src/test/java/com/panamamatrix/performance/VectorPricingEngineTest.java` | New | 35 accuracy, tail-handling, chunking, Black-Scholes confidence-interval, and input-validation tests. |
| `SIMD_Performance_Report.md` | New | This Week 2 report. |

---

## 3. Java 21 Vector API Compatibility Check

Before implementation, `FloatVector.fma` and `VectorOperators.EXP` were probed directly on Java `21.0.4`:

- `FloatVector.fma(vb, vc)`: supported (single-rounded IEEE-754 fused multiply-add, `1 * 2 + 1 = 3.0`).
- `FloatVector.lanewise(VectorOperators.EXP)`: supported (`exp(1) = 2.7182817f`, matching `(float) Math.exp(1.0)`; max abs diff over probe `1.07e-7`).
- `FloatVector.reduceLanes(VectorOperators.ADD)` and `FloatVector.max(...)`: supported.
- Required compiler/runtime flag: `--add-modules jdk.incubator.vector`.

---

## 4. `VectorPricingEngine` Architecture

```mermaid
flowchart LR
    OPT["OptionParameters (double)"] --> ENG["VectorPricingEngine (implements PricingCalculator)"]
    ENG --> BUF["Reusable 64 KB float[] zBuffer (16,384 floats)"]
    BUF --> VEC["FloatVector.SPECIES_256 (8 lanes: fma + EXP + sub + max)"]
    VEC -->|"Flush lanes every 2,048 floats"| ACC["double totalPayoff accumulator"]
    VEC -->|"Tail loop (0..7 elements)"| ACC
    ACC --> OUT["Discounted Call Price (double) + optional SE / CI"]
    OUT -.->|"Validated against"| BS["finance.BlackScholes.calculateCallPrice"]
```

### Design Highlights
- **Implements `PricingCalculator`:** Matches `double calculateCallPrice(OptionParameters option, int simulations)` cleanly with zero changes to `finance/`.
- **Chunked Memory:** Uses a reusable `16,384`-float buffer (`64 KB`) so pricing `1,000,000+` simulations never allocates one massive `float[]` array.
- **`double` Accumulation:** Flushes 8-lane `FloatVector` payoff sums into a `double` accumulator every `2,048` floats, preventing `float` summation drift for large simulation counts.
- **Tail Safety:** Handles arbitrary simulation counts and partial final chunks via `SPECIES.loopBound(count)` followed by a scalar tail loop.
- **`float` vs `double` Precision:**
  - `float` (32-bit, ~7 decimal digits) gives **8 lanes** per 256-bit vector and matches `OffHeapMemoryManager`'s `ValueLayout.JAVA_FLOAT`.
  - `double` (64-bit, ~15–17 decimal digits) is used by `OptionParameters`, `BlackScholes`, `MonteCarlo`, and the payoff accumulator in `VectorPricingEngine`.

---

## 5. Verification Tests & Numerical Accuracy

### A. Test Summary
- **`VectorBenchmarkTest`:** `TOTAL PASSED: 168 | TOTAL FAILED: 0`
  - All 46 Week 1 tests (`add`, `multiply`) preserved and passing.
  - All 122 Week 2 tests (`subtract`, `fma`, `max`, `sum`, `sumDouble`, `callPayoff`) passing across sizes `0, 1, 2, 3, 7, 8, 9, 15, 16, 17, 63, 64, 65, 1003, 100007, 1000003`, known values, null checks, and mismatched lengths.
- **`VectorPricingEngineTest`:** `TOTAL PASSED: 35 | TOTAL FAILED: 0`
  - Chunked execution test (`1,000`-float buffer, `10,003` sims vs single batch): `diff = 1.01e-07` (passes `1e-5` tolerance; tiny difference is due to flushing lane sums at `1,000`-float chunk boundaries instead of `2,048`).
  - All 13 input-validation tests (nulls, empty `z[]`, zero/negative simulations, zero chunk size, negative spot/vol/time) throw `IllegalArgumentException`.

### B. Identical-Input Accuracy (`50,000` Pre-Generated `z[]` Draws)

| Scenario | Vector (`float`) | Scalar (`float`) | Scalar (`double`) | `\|vec - scalarF\|` | `\|vec - scalarD\|` |
|---|---:|---:|---:|---:|---:|
| At-the-money (`S=100, K=100, σ=0.20, T=1`) | 10.39138 | 10.39138 | 10.39138 | `1.52e-07` | `7.47e-08` |
| In-the-money (`S=130, K=100, σ=0.20, T=1`) | 35.36320 | 35.36320 | 35.36320 | `2.70e-07` | `1.38e-07` |
| Out-of-the-money (`S=70, K=100, σ=0.20, T=1`) | 0.43384 | 0.43384 | 0.43384 | `5.81e-10` | `9.64e-09` |
| High volatility (`σ=0.60, T=1`) | 25.28022 | 25.28022 | 25.28022 | `1.56e-07` | `4.99e-08` |
| Short maturity (`T=0.25`) | 4.58922 | 4.58922 | 4.58922 | `1.14e-07` | `1.19e-07` |
| Long maturity (`T=2.0`) | 16.03509 | 16.03509 | 16.03509 | `4.68e-08` | `4.21e-07` |
| Zero volatility (`σ=0.0`) | 14.87706 | 14.87706 | 14.87706 | `0.00e+00` | `0.00e+00` |
| Zero maturity (`T=0.0`) | 10.00000 | 10.00000 | 10.00000 | `0.00e+00` | `0.00e+00` |

### C. Black-Scholes Comparison (Monte Carlo Standard Error & 95% Confidence Intervals)

Rather than assuming a fixed dollar tolerance across every volatility/strike scenario, each check computes the sample standard error (`SE = sampleStdDev / sqrt(N)`) and verifies `|MC - BS| <= 4.0 * SE`:

| Scenario | Sims (`N`) | Vector MC Price | 95% CI (`±1.96×SE`) | Black-Scholes | `\|MC - BS\|` | Distance (SE) | Result |
|---|---:|---:|---:|---:|---:|---:|---|
| ATM (`S=100, K=100, σ=0.20`) | 1,000,000 | 10.44440 | `± 0.02885` | 10.45057 | 0.00617 | `0.42 SE` | PASS |
| ITM (`S=130, K=100, σ=0.20`) | 1,000,000 | 35.43743 | `± 0.04967` | 35.44028 | 0.00285 | `0.11 SE` | PASS |
| OTM (`S=70, K=100, σ=0.20`) | 1,000,000 | 0.44142 | `± 0.00522` | 0.44145 | 0.00003 | `0.01 SE` | PASS |
| High Vol (`S=100, K=100, σ=0.60`) | 500,000 | 25.51387 | `± 0.14550` | 25.52322 | 0.00934 | `0.13 SE` | PASS |

---

## 6. Benchmark Methodology

- **Pre-generated inputs:** `a`, `b`, `c`, and `z` (standard normals) are created once before timing begins so RNG cost is excluded from SIMD compute timing.
- **Sizes:** `10,000` (fits in L2 cache), `100,000` (fits in L3 cache), and `1,000,003` (tail remainder `3`, exceeds L3 cache).
- **Warm-up & iterations (kept lighter for large arrays):**
  - Array ops: `150 / 50 / 10` warm-up, `5` rounds × `150 / 50 / 10` timed iterations.
  - Pricing: `30 / 10 / 3` warm-up, `5` rounds × `25 / 10 / 3` timed iterations.
- **Bias control:** 5 alternating rounds (`scalar -> vector`, then `vector -> scalar`), reporting **median** time and a `blackhole` checksum to prevent dead-code elimination.
- **Two JVM modes tested:** Default Java 21 (C2 auto-vectorization ON) and `-XX:-UseSuperWord` (C2 auto-vectorization OFF, true scalar baseline).

---

## 7. Measured Benchmark Results

### A. Default Java 21 (Production-like JVM, C2 Auto-Vectorization ON)

#### Size: `10,000` floats (remainder `0`)
| Operation | Scalar (ms) | Vector (ms) | Speedup | Vector Throughput | Note |
|---|---:|---:|---:|---:|---|
| `add` | 0.00312 | 0.00301 | 1.037× | 3,319.3 M/s | Roughly equal |
| `multiply` | 0.00298 | 0.00287 | 1.037× | 3,480.3 M/s | Roughly equal |
| `subtract` | 0.00291 | 0.00286 | 1.017× | 3,495.7 M/s | Roughly equal |
| `fma` | 0.00524 | 0.00510 | 1.027× | 1,961.8 M/s | Roughly equal |
| `max` | 0.00491 | 0.00518 | 0.948× | 1,931.0 M/s | Scalar slightly faster |
| `sum` (`float`) | 0.02448 | 0.00320 | **7.647×** | 3,123.7 M/s | **Vector faster** |
| `sumDouble` | 0.02434 | 0.00283 | **8.591×** | 3,529.4 M/s | **Vector faster** |
| `callPayoff` | 0.00265 | 0.00305 | 0.868× | 3,275.1 M/s | Scalar slightly faster |
| `PRICING (MC)` | `0.32394` (`sf`) / `0.27466` (`sd`) | `0.98851` | `0.328×` vs `sf` / `0.278×` vs `sd` | 10.12 Msims/s | *Cold JIT warm-up anomaly — see Section 8* |

#### Size: `100,000` floats (remainder `0`)
| Operation | Scalar (ms) | Vector (ms) | Speedup | Vector Throughput | Note |
|---|---:|---:|---:|---:|---|
| `add` | 0.04260 | 0.04740 | 0.899× | 2,109.5 M/s | Scalar slightly faster |
| `multiply` | 0.04879 | 0.04556 | 1.071× | 2,194.9 M/s | Vector slightly faster |
| `subtract` | 0.03883 | 0.03916 | 0.992× | 2,553.9 M/s | Roughly equal |
| `fma` | 0.05817 | 0.05950 | 0.978× | 1,680.7 M/s | Roughly equal |
| `max` | 0.05708 | 0.04655 | 1.226× | 2,148.0 M/s | Vector faster |
| `sum` (`float`) | 0.20572 | 0.02828 | **7.275×** | 3,536.6 M/s | **Vector faster** |
| `sumDouble` | 0.20299 | 0.02608 | **7.784×** | 3,834.6 M/s | **Vector faster** |
| `callPayoff` | 0.03587 | 0.03943 | 0.910× | 2,536.1 M/s | Scalar slightly faster |
| **`PRICING (MC)`** | `2.94681` (`sf`) / `2.32916` (`sd`) | **`0.21731`** | **`13.560×` vs `sf` / `10.718×` vs `sd`** | **460.17 Msims/s** | **Vector dramatically faster** |

#### Size: `1,000,003` floats (remainder `3`)
| Operation | Scalar (ms) | Vector (ms) | Speedup | Vector Throughput | Note |
|---|---:|---:|---:|---:|---|
| `add` | 1.26962 | 1.35787 | 0.935× | 736.4 M/s | Scalar slightly faster |
| `multiply` | 0.95803 | 0.87062 | 1.100× | 1,148.6 M/s | Vector slightly faster |
| `subtract` | 0.92835 | 0.85397 | 1.087× | 1,171.0 M/s | Vector slightly faster |
| `fma` | 1.21600 | 1.27005 | 0.957× | 787.4 M/s | Roughly equal |
| `max` | 0.94694 | 0.98242 | 0.964× | 1,017.9 M/s | Roughly equal |
| `sum` (`float`) | 1.88264 | 0.25577 | **7.361×** | 3,909.8 M/s | **Vector faster** |
| `sumDouble` | 2.44017 | 0.42124 | **5.793×** | 2,374.0 M/s | **Vector faster** |
| `callPayoff` | 1.18916 | 1.41119 | 0.843× | 708.6 M/s | Scalar slightly faster |
| **`PRICING (MC)`** | `27.19870` (`sf`) / `20.11907` (`sd`) | **`1.55847`** | **`17.452×` vs `sf` / `12.910×` vs `sd`** | **641.66 Msims/s** | **Vector dramatically faster** |

---

### B. Diagnostic Mode: `-XX:-UseSuperWord` (C2 Auto-Vectorization OFF)

| Operation | `10,000` Speedup | `100,000` Speedup | `1,000,003` Speedup |
|---|---:|---:|---:|
| `add` | 3.162× | 1.891× | 1.284× |
| `multiply` | 2.240× | 2.052× | 1.341× |
| `subtract` | 2.463× | 2.223× | 1.509× |
| `fma` | 2.850× | 1.929× | 1.148× |
| `max` | 6.912× | 5.450× | 2.335× |
| `sum` (`float`) | 7.873× | 8.022× | 7.728× |
| `sumDouble` | 8.149× | 8.635× | 7.804× |
| `callPayoff` | 7.468× | 5.816× | 3.956× |
| `PRICING (MC)` vs `scalarF` | `0.357×` *(warm-up)* | **20.109×** | **19.790×** |
| `PRICING (MC)` vs `scalarD` | `0.221×` *(warm-up)* | **14.168×** | **14.024×** |

---

## 8. Honest Analysis & Key Findings

1. **Compute-bound pricing is where Java Vector API truly shines:**  
   Unlike `add`/`multiply` (1 FLOP per 12 bytes transferred), `VectorPricingEngine.priceVector` reads only **4 bytes** (`z[i]`) and performs `fma` + `EXP` + `sub` + `max` + `add` inside vector registers without writing intermediate arrays to RAM. Once JIT-compiled, it delivers **13.6× – 17.5×** speedup over `scalarF` and **10.7× – 12.9×** over `scalarD` even on **default Java 21**.
2. **Reductions (`sum`, `sumDouble`) gain ~6× – 8.6× even on default Java 21:**  
   Because IEEE-754 floating-point addition is not strictly associative, HotSpot C2 refuses to auto-vectorize `total += a[i]`. Maintaining 8 independent lanes via `FloatVector` breaks the loop-carried dependency and achieves near-ideal 256-bit speedup.
3. **Simple element-wise ops stay near ~1× under default Java 21:**  
   HotSpot C2 auto-vectorizes simple loops (`add`, `multiply`, `subtract`, `fma`, `max`, `callPayoff`). Turning off auto-vectorization (`-XX:-UseSuperWord`) reveals the underlying hardware SIMD speedup (**1.1× – 6.9×** depending on op and cache residency).
4. **Why `10,000`-sim `PRICING (MC)` was slower (`0.99 ms`) than `100,000`-sim (`0.22 ms`):**  
   This is a classic JVM **warm-up effect**: at `10,000` (the very first time `priceVector` executed, with only `30` warm-up calls), the `VectorOperators.EXP` path had not finished optimizing/inlining yet. By the time `100,000` and `1,000,003` ran, `priceVector` ran at **460 – 642 Msims/s**. A future JMH benchmark (with longer isolated forks) can eliminate that cold-start artifact completely.
5. **Why `scalarD` beat `scalarF` (`20.1 ms` vs `27.2 ms` at 1M):**  
   Java's `Math.exp` takes `double`, so the scalar `float` loop pays extra `float ↔ double` conversions on every iteration (and `Math.fma` overhead). Vector API's `VectorOperators.EXP` avoids scalar `Math.exp` altogether.

---

## 9. Issues & Dependencies for Other Team Members

- **Prachi (`finance/`):** `test/java/com/panamamatrix/finance/PricingValidationTest.java` declares `package com.panamamatrix.integration; public class PricingIntegration` and writes `PricingCalculator calculator = new MonteCarlo();`, but `MonteCarlo` does not yet declare `implements PricingCalculator` and its `calculateCallPrice` method is `static`. *(Note: `VectorPricingEngine` implements `PricingCalculator` cleanly without touching her files.)*
- **Prasad (`memory/`):** `OffHeapMemoryManager` keeps `MemorySegment memory` `private` with no getter. Adding a read-only `getMemorySegment()` accessor in Week 3 will allow zero-copy `FloatVector.fromMemorySegment(...)` integration.
- **Vighneshwara (`nativeinterop/`):** His remote branch (`bb33fa9`) appears diverged from `main` (shows deletions of `finance/`, `memory/`, `Main.java`, `performance/` in diff against `origin/main`). Coordinate before merging into `main`.
- **Shared `pom.xml`:** Still an incomplete XML fragment (no `<project>` root). Completing it with `--add-modules jdk.incubator.vector` and JUnit 5 / JMH plugins would let the whole team run `mvn test` uniformly.

---

## 10. How to Compile & Run (Java 21)

```powershell
# Compile (outputs into build\classes; keeps repository source clean)
javac --add-modules jdk.incubator.vector -d build\classes `
  src\main\java\com\panamamatrix\finance\OptionParameters.java `
  src\main\java\com\panamamatrix\finance\PricingCalculator.java `
  src\main\java\com\panamamatrix\finance\BlackScholes.java `
  src\main\java\com\panamamatrix\performance\ScalarBenchmark.java `
  src\main\java\com\panamamatrix\performance\VectorBenchmark.java `
  src\main\java\com\panamamatrix\performance\VectorizationDemo.java `
  src\main\java\com\panamamatrix\performance\VectorPricingEngine.java `
  src\main\java\com\panamamatrix\performance\Week2BenchmarkRunner.java `
  src\test\java\com\panamamatrix\performance\VectorBenchmarkTest.java `
  src\test\java\com\panamamatrix\performance\VectorPricingEngineTest.java

# Run tests (168 + 35 = 203 checks)
java --add-modules jdk.incubator.vector -cp build\classes com.panamamatrix.performance.VectorBenchmarkTest
java --add-modules jdk.incubator.vector -cp build\classes com.panamamatrix.performance.VectorPricingEngineTest

# Run pricing engine demo
java --add-modules jdk.incubator.vector -cp build\classes com.panamamatrix.performance.VectorPricingEngine

# Run benchmarks (default JVM and diagnostic -XX:-UseSuperWord)
java --add-modules jdk.incubator.vector -cp build\classes com.panamamatrix.performance.Week2BenchmarkRunner
java --add-modules jdk.incubator.vector -XX:-UseSuperWord -cp build\classes com.panamamatrix.performance.Week2BenchmarkRunner
```

