# SIMD Research & Initial Integration Design — PanamaMatrix

**Module Owner:** Vaibhava (Vector API, SIMD Implementation & Performance Benchmarking)  
**Project:** PanamaMatrix – Off-Heap Quantitative Pricing Engine  
**Package:** `com.panamamatrix.performance`  
**Environment Used:** Java `21.0.4` (LTS), Windows 11 (`amd64`), Intel Core i7-8650U (4 cores / 8 logical processors)

---

## 1. What is SIMD? (Simple Explanation)

**SIMD** stands for **Single Instruction, Multiple Data**.

Imagine you have 8 pairs of numbers to add:

- **Scalar processing (one at a time):** Like a cashier scanning 1 item per second. To scan 8 items, the CPU runs 8 separate add instructions.
- **SIMD processing (several at once):** Like a wide scanner that scans **8 items in a single step**. The CPU packs 8 numbers into a single wide register and runs **1 add instruction** on all 8 pairs at the same time.

```text
Scalar (1 float per instruction):
  a[0] + b[0] -> result[0]
  a[1] + b[1] -> result[1]
  ... (8 separate steps)

SIMD with 256-bit registers (8 floats per instruction):
  [ a[0], a[1], a[2], a[3], a[4], a[5], a[6], a[7] ]
+ [ b[0], b[1], b[2], b[3], b[4], b[5], b[6], b[7] ]
-----------------------------------------------------
= [ r[0], r[1], r[2], r[3], r[4], r[5], r[6], r[7] ]   (1 vector step)
```

In a quantitative pricing engine like **PanamaMatrix**, we perform the same math formula across thousands or millions of numbers (market prices, random draws, payoffs, sensitivities). That pattern maps naturally to SIMD.

---

## 2. What is the Java Vector API?

The **Java Vector API** (`jdk.incubator.vector`) lets Java developers write explicit SIMD calculations in pure Java without writing C or assembly code. At runtime, the HotSpot JIT compiler translates operations like `va.add(vb)` and `va.mul(vb)` into the CPU's native vector instructions (such as **AVX2** on x86-64 CPUs).

### Important Java 21 / 22 Note
The Vector API is an **incubator module** in both Java 21 (6th Incubator) and Java 22 (7th Incubator). To compile and run code using it, you must pass:

```text
--add-modules jdk.incubator.vector
```

Because it is incubating, `javac` and `java` print an informational warning (`using incubating module(s): jdk.incubator.vector`). That is expected.

---

## 3. Understanding `FloatVector` and `FloatVector.SPECIES_256`

- A **`FloatVector`** represents a fixed-size group (vector) of `float` values that the CPU processes together.
- A **`VectorSpecies<Float>`** defines the **shape** (bit width and number of elements/lanes) of the vector.
- A Java `float` occupies **32 bits** (4 bytes).

Therefore, for **`FloatVector.SPECIES_256`**:

```text
256 bits / 32 bits per float = 8 float lanes per vector
```

| Species | Bit Width | `float` Lanes | `double` Lanes | Notes |
|---|---|---|---|---|
| `SPECIES_64` | 64-bit | 2 | 1 | Smallest standard species |
| `SPECIES_128` | 128-bit | 4 | 2 | Baseline SSE/NEON width |
| `SPECIES_256` | 256-bit | **8** | 4 | Used in `VectorBenchmark` (AVX2 width) |
| `SPECIES_512` | 512-bit | 16 | 8 | Requires AVX-512 hardware |
| `SPECIES_PREFERRED` | CPU-dependent | Auto | Auto | Matches the best width supported by the current CPU |

On this test machine (Intel Core i7-8650U), `FloatVector.SPECIES_PREFERRED` reported:

```text
Species[float, 8, S_256_BIT] (8 floats/vector)
```

So `SPECIES_256` matches the hardware's preferred 256-bit vector width directly.

---

## 4. Handling Arbitrary Array Sizes (`loopBound` + Tail Loop)

Real arrays are not always a multiple of 8. Calling `FloatVector.fromArray(SPECIES, a, i)` when fewer than 8 elements remain would throw an `IndexOutOfBoundsException`.

`VectorBenchmark` handles **any array length** in two steps:

1. **Vector loop** up to `int upperBound = SPECIES.loopBound(a.length);`  
   `loopBound(n)` rounds `n` **down** to the largest multiple of 8 that is `<= n`.
2. **Scalar tail loop** from `i = upperBound` to `a.length - 1`  
   Processes the remaining `0` to `7` elements safely one at a time.

### Worked Examples (`SPECIES.length() == 8`)

| Array Length `n` | `upperBound` | Full Vector Steps | Tail Elements (Scalar) |
|---|---|---|---|
| `0` | `0` | `0` | `0` |
| `5` | `0` | `0` | `5` (indices `0..4`) |
| `8` | `8` | `1` (indices `0..7`) | `0` |
| `10` | `8` | `1` (indices `0..7`) | `2` (indices `8..9`) |
| `1,000,003` | `1,000,000` | `125,000` | `3` (indices `1000000..1000002`) |

---

## 5. Existing Project Inspection Summary

Before making changes, the existing project was inspected:

- **Already implemented:**
  - `ScalarBenchmark.add(float[] a, float[] b, float[] result)` (with equal-length check).
  - `VectorBenchmark.add(float[] a, float[] b, float[] result)` (with `FloatVector.SPECIES_256`, `loopBound`, and scalar tail loop).
  - `VectorizationDemo.java` (addition only, constant input values, only 1 warm-up call and 10 timed iterations).
- **Missing before this task:**
  - `ScalarBenchmark.multiply(...)`
  - `VectorBenchmark.multiply(...)`
  - Fair benchmark covering both addition and multiplication with warm-up, repeated runs, varied input data, and non-multiple-of-8 array sizes.
  - Automated verification tests for `com.panamamatrix.performance`.
  - `SIMD_Research.md` and initial integration design.
- **Unchanged (outside SIMD module scope):**
  - `pom.xml` (left untouched per team plan; currently an incomplete Maven fragment — see Section 10).
  - `memory/`, `finance/`, `ingestion/`, `nativeinterop/`, `Main.java`, `docs/project-overview.md`, root `OptionParameters.java`, `test/java/com/panamamatrix/finance/PricingTest.java`.

---

## 6. Changes Implemented (Your SIMD Module Only)

| File | What Changed |
|---|---|
| `src/main/java/com/panamamatrix/performance/ScalarBenchmark.java` | Kept `add(...)` unchanged. Added `multiply(float[] a, float[] b, float[] result)` with equal-length validation and a standard scalar loop. |
| `src/main/java/com/panamamatrix/performance/VectorBenchmark.java` | Kept `add(...)` unchanged. Added `multiply(float[] a, float[] b, float[] result)` using `FloatVector.SPECIES_256`, `va.mul(vb)`, `SPECIES.loopBound(a.length)`, and scalar tail loop. Added read-only helpers: `getLaneCount()`, `getSpeciesBitSize()`, `getPreferredSpecies()`. |
| `src/main/java/com/panamamatrix/performance/VectorizationDemo.java` | Upgraded to benchmark both `add` and `multiply` across sizes `10,000`, `100,000`, and `1,000,003` (remainder `3`), using varied seeded random floats, warm-up iterations, 7 repeated timed rounds (alternating scalar/vector order), median & mean per-call time, a checksum to prevent dead-code elimination, and exact-match checks. |
| `src/test/java/com/panamamatrix/performance/VectorBenchmarkTest.java` | New standalone verification test class (no external dependency required) checking exact IEEE-754 bit equality across 16 array sizes (`0` to `1,000,003`), known hand-checked values, edge values, and `IllegalArgumentException` for mismatched array lengths. |

---

## 7. Verification Test Results

Executed with Java `21.0.4` and `--add-modules jdk.incubator.vector`:

- Sizes tested (both `add` and `multiply`): `0, 1, 2, 3, 7, 8, 9, 15, 16, 17, 63, 64, 65, 1003, 100007, 1000003` (covers empty, `< 8`, exact multiples of `8`, and remainders `1, 2, 3, 7`).
- Hand-checked known values (`1..10` and `10..100`): exact match for all 4 methods.
- Edge values (`0.0f`, `-0.0f`, negatives, decimals, `1e-6f`, `-1e6f`): exact IEEE-754 bit match via `Arrays.equals`.
- Invalid inputs (mismatched `a`/`b` and `a`/`result` lengths): all 4 methods throw `IllegalArgumentException`.

**Summary:** `TOTAL PASSED: 46 | TOTAL FAILED: 0` (exit code `0`).

---

## 8. Fair Benchmark Methodology & Measured Results

### Why Warm-Up and Repeated Runs Matter
Java starts running bytecode in **interpreted mode** and only compiles hot loops to optimized machine code (via HotSpot C2) after many calls. Timing a single run or 1 warm-up call mixes compilation overhead into the measurement.

`VectorizationDemo` therefore uses:
- Varied inputs (`1.0f` to `101.0f`, seeded `Random` so runs are reproducible).
- Dedicated warm-up iterations (`500` for 10k, `200` for 100k, `50` for 1M).
- `7` repeated timed rounds per operation, alternating execution order (`scalar -> vector`, then `vector -> scalar`) to reduce bias.
- Both **median** and **mean** per-call time reported (median resists occasional OS pauses/GC spikes).
- A checksum (`blackhole`) printed at the end so the JIT cannot optimize away the loops.
- `Arrays.equals` verification for every size and operation (`true` in every case).

### Result Set A: Default Java 21 Settings (Production-like JVM)

| Array Size | Remainder | Operation | Match | Scalar Median (ms) | Vector Median (ms) | Speedup (Scalar / Vector) | Observation |
|---|---|---|---|---:|---:|---:|---|
| 10,000 | 0 | Addition | `true` | 0.00325 | 0.00321 | **1.011x** | Roughly equal |
| 10,000 | 0 | Multiplication | `true` | 0.00365 | 0.00366 | **0.996x** | Roughly equal |
| 100,000 | 0 | Addition | `true` | 0.04427 | 0.04338 | **1.021x** | Roughly equal |
| 100,000 | 0 | Multiplication | `true` | 0.04396 | 0.04292 | **1.024x** | Roughly equal |
| 1,000,003 | 3 | Addition | `true` | 1.14264 | 1.19074 | **0.960x** | Roughly equal |
| 1,000,003 | 3 | Multiplication | `true` | 1.27658 | 1.33151 | **0.959x** | Roughly equal |

### Result Set B: Diagnostic Run with `-XX:-UseSuperWord` (C2 Auto-Vectorization Disabled)

To test *why* Result Set A showed `~1.0x`, the exact same benchmark was run with `-XX:-UseSuperWord`, which prevents HotSpot C2 from automatically vectorizing the simple scalar `for` loops:

| Array Size | Remainder | Operation | Match | Scalar Median (ms) | Vector Median (ms) | Speedup (Scalar / Vector) | Observation |
|---|---|---|---|---:|---:|---:|---|
| 10,000 | 0 | Addition | `true` | 0.00865 | 0.00269 | **3.215x** | Vector faster |
| 10,000 | 0 | Multiplication | `true` | 0.00807 | 0.00245 | **3.291x** | Vector faster |
| 100,000 | 0 | Addition | `true` | 0.08558 | 0.04161 | **2.057x** | Vector faster |
| 100,000 | 0 | Multiplication | `true` | 0.11172 | 0.05343 | **2.091x** | Vector faster |
| 1,000,003 | 3 | Addition | `true` | 1.40129 | 0.99285 | **1.411x** | Vector faster |
| 1,000,003 | 3 | Multiplication | `true` | 1.43986 | 0.95630 | **1.506x** | Vector faster |

### Key Conclusions (Honest, Evidence-Based)
1. **Do not claim simple `FloatVector` `add`/`mul` is automatically faster than a plain Java loop on default HotSpot.** Under default JVM flags, C2 auto-vectorization already optimizes `result[i] = a[i] + b[i]` and `result[i] = a[i] * b[i]`, resulting in `~0.96x–1.02x` (virtually identical speed).
2. **True SIMD hardware parallelism is real and measurable:** When compared against non-vectorized scalar execution (`-XX:-UseSuperWord`), explicit `FloatVector.SPECIES_256` is **3.2x–3.3x faster** at 10,000 floats, **~2.1x faster** at 100,000 floats, and **~1.4x–1.5x faster** at 1,000,003 floats.
3. **Memory bandwidth limits simple element-wise math at large sizes:** Each addition or multiplication reads 8 bytes (`a[i]`, `b[i]`) and writes 4 bytes (`result[i]`) = **12 bytes per 1 FLOP**. When arrays exceed the CPU cache (at 1,000,003 floats, the 3 arrays total ~12 MB), waiting on RAM limits speedup regardless of how fast the ALU executes.
4. **Why explicit Vector API still matters for PanamaMatrix:** Complex pricing formulas (fused operations, `max(x, 0)`, reductions, `MemorySegment` off-heap reads, and batched Greeks) have much higher arithmetic intensity and are far less likely to be reliably auto-vectorized by C2.

---

## 9. Initial SIMD Integration Design for PanamaMatrix

### Architecture Fit

```mermaid
flowchart LR
    MD["Market Data / OptionParameters"] --> OFF["memory.OffHeapMemoryManager (MemorySegment)"]
    OFF -->|"FloatVector.fromMemorySegment (or array batch)"| VEC["performance.VectorBenchmark / VectorMathOps"]
    VEC -->|"Batched drift, payoff, reduction"| MC["finance.MonteCarlo & BlackScholes"]
    MC --> OUT["Option Price & Greeks (Delta, Gamma, Vega, Theta)"]
```

### How the Modules Connect Cleanly (Future Weeks)

1. **Off-Heap Memory Bridge (`memory` -> `performance`)**
   - Currently `OffHeapMemoryManager` stores `float` values inside a `java.lang.foreign.MemorySegment` and exposes single-element `readFloat(long)` / `writeFloat(long, float)`.
   - In a future integration step (with Prasad's approval to add a read-only `getMemorySegment()` accessor), the Vector API can read directly from off-heap memory with **zero heap array copies**:
     ```java
     FloatVector v = FloatVector.fromMemorySegment(
         FloatVector.SPECIES_256,
         segment,
         byteOffset,
         ByteOrder.nativeOrder()
     );
     ```
   - This avoids allocating temporary `float[]` buffers on the Java heap and reduces GC pressure.

2. **Batched Monte Carlo Pricing (`finance` -> `performance`)**
   - Right now `MonteCarlo.calculateCallPrice(...)` runs one simulation at a time inside a loop using `double` and `random.nextGaussian()`:
     ```text
     finalStockPrice = S * exp(drift + diffusion * z)
     payoff = max(finalStockPrice - K, 0)
     totalPayoff += payoff
     ```
   - To vectorize this effectively:
     - **Step 1 (Batching):** Pre-generate a batch of random normal values `z[]` (e.g., 1024 or 4096 values per chunk — fits in L1/L2 cache!) instead of calling `nextGaussian()` inside the SIMD loop.
     - **Step 2 (Vectorized math):** Compute `drift + diffusion * z` using `fma`/`mul`/`add`, apply `exp` (via vector lane operation `lanewise(VectorOperators.EXP)` or native C batch library from `nativeinterop`), clamp with `.max(0)`, and sum across lanes with `.reduceLanes(VectorOperators.ADD)`.
     - **Step 3 (Higher arithmetic intensity):** Because several math operations run on each loaded value before writing the reduced sum, the workload becomes compute-bound instead of RAM-bandwidth-bound — where explicit SIMD delivers much clearer gains over scalar code.

3. **Precision Decision: `float` vs `double`**
   - `VectorBenchmark` currently uses `FloatVector` (`32-bit float`, 8 lanes per 256-bit vector) — great for throughput and matching `OffHeapMemoryManager` (which allocates `ValueLayout.JAVA_FLOAT`).
   - `MonteCarlo` and `OptionParameters` currently use `double` (`64-bit double`).
   - **Design recommendation:** Keep `FloatVector` for float off-heap buffers and fast approximations, and add a matching `DoubleVector.SPECIES_256` (4 `double` lanes) path in Week 2+ if exact financial precision is required by `finance`. Measure accuracy vs. `BlackScholes` before choosing one globally.

4. **Platform & JDK Alignment**
   - Use `FloatVector.SPECIES_PREFERRED` as an option for future production code so machines with AVX-512 (512-bit) or ARM NEON (128-bit) automatically pick their best vector width.
   - Align the team's JDK version (currently `docs/project-overview.md` cites **Java 22**, while this machine has **Java 21.0.4**). In Java 21, `java.lang.foreign` requires `--enable-preview`; in Java 22+, it is finalized. In both versions, `jdk.incubator.vector` requires `--add-modules jdk.incubator.vector`.

5. **Suggested Next Steps (Week 2–4 Roadmap)**
   - **Week 2:** Add `DoubleVector` operations, fused multiply-add (`fma`), and `reduceLanes(VectorOperators.ADD)` helper; add JMH benchmarking if the team fixes `pom.xml`.
   - **Week 3:** Integrate batched `MemorySegment` vector reads once `OffHeapMemoryManager` exposes its segment safely; prototype vectorized Monte Carlo payoff batching and compare accuracy + speed against Prachi's scalar `MonteCarlo` and `BlackScholes`.
   - **Week 4:** Run full end-to-end benchmarks with Generational ZGC enabled and compare Java Vector API vs. Vighneshwara's native C implementation.

---

## 10. How to Compile & Run (Java 21, Without Modifying `pom.xml`)

> Note: `pom.xml` currently contains only a `<dependency>` and `<plugin>` snippet rather than a complete Maven `<project>` file, so this module is compiled and run directly using `javac`/`java` with `--add-modules jdk.incubator.vector`.

From the inner project root (`PanamaMatrix-Off-Heap-Quantitative-Pricing-Engine-main/`):

```powershell
# Compile performance module + standalone tests into a build directory
javac --add-modules jdk.incubator.vector -d build\classes `
  src\main\java\com\panamamatrix\performance\ScalarBenchmark.java `
  src\main\java\com\panamamatrix\performance\VectorBenchmark.java `
  src\main\java\com\panamamatrix\performance\VectorizationDemo.java `
  src\test\java\com\panamamatrix\performance\VectorBenchmarkTest.java

# Run standalone verification tests
java --add-modules jdk.incubator.vector -cp build\classes com.panamamatrix.performance.VectorBenchmarkTest

# Run fair benchmark demo (default JVM flags)
java --add-modules jdk.incubator.vector -cp build\classes com.panamamatrix.performance.VectorizationDemo

# Optional diagnostic: compare against non-auto-vectorized scalar loops
java --add-modules jdk.incubator.vector -XX:-UseSuperWord -cp build\classes com.panamamatrix.performance.VectorizationDemo
```

