package com.panamamatrix.performance;

import com.panamamatrix.finance.BlackScholes;
import com.panamamatrix.finance.MonteCarlo;
import com.panamamatrix.finance.OptionParameters;

import java.util.Arrays;
import java.util.Locale;
import java.util.Random;

/**
 * Week 3 comprehensive benchmark comparing:
 * <ul>
 *   <li><b>Reductions (kernel-only):</b> Scalar vs Week 2 Vector vs Week 3 4-way unrolled Vector.</li>
 *   <li><b>Pricing (kernel-only, identical pre-generated z[]):</b> scalar float, scalar double,
 *       Week 2 Vector, Week 3 2-way unrolled Vector, scalar antithetic, and vector antithetic.</li>
 *   <li><b>End-to-end pricing (including RNG):</b> {@code finance.MonteCarlo}, Week 2
 *       {@link VectorPricingEngine}, and Week 3 {@link OptimizedVectorPricingEngine}
 *       (both standard and antithetic).</li>
 * </ul>
 *
 * <p>Uses explicit JIT warm-up before timing even the smallest size (10,000) to avoid
 * the cold-start {@code VectorOperators.EXP} anomaly observed in Week 2.</p>
 */
public class Week3BenchmarkRunner {

    private static final int ROUNDS = 5;
    private static double blackhole = 0.0;

    @FunctionalInterface
    private interface TimedAction {
        double run();
    }

    public static void main(String[] args) {

        int[] sizes = { 10_000, 100_000, 1_000_003, 5_000_003 };
        int[] redWarmup = { 200, 60, 15, 5 };
        int[] redIters = { 200, 60, 15, 5 };
        int[] kernWarmup = { 100, 20, 5, 2 };
        int[] kernIters = { 40, 15, 5, 2 };
        int[] e2eWarmup = { 10, 5, 2, 1 };
        int[] e2eIters = { 10, 5, 2, 1 };

        final float fS = 100.0f, fK = 100.0f, fR = 0.05f, fSigma = 0.20f, fT = 1.0f;
        final OptionParameters option = new OptionParameters(100.0, 100.0, 0.05, 0.20, 1.0);
        final double bsPrice = BlackScholes.calculateCallPrice(option);

        System.out.println("=========================================================================");
        System.out.println("       PANAMAMATRIX WEEK 3 SIMD BENCHMARK (JAVA VECTOR API)");
        System.out.println("=========================================================================");
        System.out.println("Java Version      : " + System.getProperty("java.version"));
        System.out.println("OS / Arch         : " + System.getProperty("os.name")
                + " (" + System.getProperty("os.arch") + ")");
        System.out.println("Configured Species: FloatVector.SPECIES_256 ("
                + VectorBenchmark.getSpeciesBitSize() + " bits, "
                + VectorBenchmark.getLaneCount() + " floats/vector)");
        System.out.println("Preferred Species : " + VectorBenchmark.getPreferredSpecies()
                + " (" + VectorBenchmark.getPreferredSpecies().length() + " floats/vector)");
        System.out.println("Timed Rounds      : " + ROUNDS + " (alternating execution order)");
        System.out.printf(Locale.US, "Black-Scholes Ref : %.6f%n", bsPrice);
        System.out.println();

        // Global pre-warmup so VectorOperators.EXP is already JIT-compiled before 10k timing
        prewarmVectorPricing(fS, fK, fR, fSigma, fT);

        // Pre-benchmark correctness sanity check on 10,003 draws
        verifyCorrectnessBeforeTiming(fS, fK, fR, fSigma, fT);

        VectorPricingEngine w2Engine = new VectorPricingEngine(42L, VectorPricingEngine.DEFAULT_CHUNK_SIZE);
        OptimizedVectorPricingEngine w3Engine = new OptimizedVectorPricingEngine(42L, OptimizedVectorPricingEngine.DEFAULT_CHUNK_SIZE);

        for (int idx = 0; idx < sizes.length; idx++) {
            int size = sizes[idx];
            int rem = size % VectorBenchmark.getLaneCount();

            float[] a = createVariedFloats(size, 42L, 1.0f, 100.0f);
            float[] z = VectorPricingEngine.generateStandardNormals(size, 42L);
            float[] zHalf = Arrays.copyOf(z, Math.max(1, size / 2));

            System.out.println("-------------------------------------------------------------------------");
            System.out.printf(Locale.US, "SIZE: %,d elements (tail remainder mod 8: %d, mod 32: %d)%n",
                    size, rem, size % 32);
            System.out.println("-------------------------------------------------------------------------");

            // 1. Reductions (kernel-only): Scalar vs W2 vs W3 (4-way unrolled)
            benchmarkReductions("sum (float)", size, redWarmup[idx], redIters[idx],
                    () -> ScalarBenchmark.sum(a),
                    () -> VectorBenchmark.sum(a),
                    () -> OptimizedVectorPricingEngine.sumUnrolled(a));

            benchmarkReductions("sumDouble", size, redWarmup[idx], redIters[idx],
                    () -> ScalarBenchmark.sumDouble(a),
                    () -> VectorBenchmark.sumDouble(a),
                    () -> OptimizedVectorPricingEngine.sumDoubleUnrolled(a));

            // 2. Pricing Kernel-Only (pre-generated identical z[] for standard; zHalf for antithetic = same total sims!)
            benchmarkPricingKernel(size, kernWarmup[idx], kernIters[idx], fS, fK, fR, fSigma, fT, z, zHalf);

            // 3. End-to-End Pricing (INCLUDES RNG generation!)
            // Skip 5M MonteCarlo scalar end-to-end only if very slow? Actually measure up to 1M cleanly, 5M for W2/W3.
            benchmarkEndToEnd(size, e2eWarmup[idx], e2eIters[idx], option, w2Engine, w3Engine, size <= 1_000_003);

            System.out.println();
        }

        System.out.printf(Locale.US, "Checksum (prevents dead-code elimination): %.4f%n", blackhole);
        System.out.println("=========================================================================");
    }

    private static void prewarmVectorPricing(float s, float k, float r, float sigma, float t) {
        float[] warmZ = VectorPricingEngine.generateStandardNormals(16_384, 7L);
        for (int i = 0; i < 60; i++) {
            blackhole += VectorPricingEngine.priceScalar(s, k, r, sigma, t, warmZ);
            blackhole += VectorPricingEngine.priceScalarDouble(s, k, r, sigma, t, warmZ);
            blackhole += VectorPricingEngine.priceVector(s, k, r, sigma, t, warmZ);
            blackhole += OptimizedVectorPricingEngine.priceVectorUnrolled(s, k, r, sigma, t, warmZ);
            blackhole += OptimizedVectorPricingEngine.priceScalarAntithetic(s, k, r, sigma, t, warmZ);
            blackhole += OptimizedVectorPricingEngine.priceVectorAntithetic(s, k, r, sigma, t, warmZ);
        }
    }

    private static void verifyCorrectnessBeforeTiming(float s, float k, float r, float sigma, float t) {
        float[] z = VectorPricingEngine.generateStandardNormals(10_003, 999L);
        double sf = VectorPricingEngine.priceScalar(s, k, r, sigma, t, z);
        double w2 = VectorPricingEngine.priceVector(s, k, r, sigma, t, z);
        double w3 = OptimizedVectorPricingEngine.priceVectorUnrolled(s, k, r, sigma, t, z);
        double sa = OptimizedVectorPricingEngine.priceScalarAntithetic(s, k, r, sigma, t, z);
        double va = OptimizedVectorPricingEngine.priceVectorAntithetic(s, k, r, sigma, t, z);

        double diffW3 = Math.abs(w3 - sf);
        double diffAnti = Math.abs(va - sa);
        if (diffW3 > 1e-4 || diffAnti > 1e-4) {
            throw new IllegalStateException(
                    "Correctness check failed before timing: diffW3=" + diffW3 + ", diffAnti=" + diffAnti);
        }
        System.out.printf(Locale.US,
                "Pre-Timing Correctness: PASS (|W3-sf|=%.2e, |W3Anti-sAnti|=%.2e, |W3-W2|=%.2e)%n%n",
                diffW3, diffAnti, Math.abs(w3 - w2));
    }

    private static void benchmarkReductions(
            String name,
            int size,
            int warmup,
            int iters,
            TimedAction scalar,
            TimedAction w2Vec,
            TimedAction w3Vec) {

        for (int w = 0; w < warmup; w++) {
            blackhole += scalar.run() + w2Vec.run() + w3Vec.run();
        }

        double[] sMs = new double[ROUNDS];
        double[] w2Ms = new double[ROUNDS];
        double[] w3Ms = new double[ROUNDS];

        for (int r = 0; r < ROUNDS; r++) {
            if (r % 2 == 0) {
                sMs[r] = timeAvgMs(scalar, iters);
                w2Ms[r] = timeAvgMs(w2Vec, iters);
                w3Ms[r] = timeAvgMs(w3Vec, iters);
            } else {
                w3Ms[r] = timeAvgMs(w3Vec, iters);
                w2Ms[r] = timeAvgMs(w2Vec, iters);
                sMs[r] = timeAvgMs(scalar, iters);
            }
        }

        double sMed = median(sMs);
        double w2Med = median(w2Ms);
        double w3Med = median(w3Ms);
        double w3Mops = (size / (w3Med / 1000.0)) / 1_000_000.0;

        System.out.printf(Locale.US,
                "  %-15s | scalar=%7.4f ms | W2=%7.4f ms (%5.2fx) | W3=%7.4f ms (%5.2fx vs S, %4.2fx vs W2) | W3=%7.1f M/s%n",
                name, sMed, w2Med, sMed / w2Med, w3Med, sMed / w3Med, w2Med / w3Med, w3Mops);
    }

    private static void benchmarkPricingKernel(
            int size,
            int warmup,
            int iters,
            float s, float k, float r, float sigma, float t,
            float[] z,
            float[] zHalf) {

        TimedAction aSF = () -> VectorPricingEngine.priceScalar(s, k, r, sigma, t, z);
        TimedAction aSD = () -> VectorPricingEngine.priceScalarDouble(s, k, r, sigma, t, z);
        TimedAction aW2 = () -> VectorPricingEngine.priceVector(s, k, r, sigma, t, z);
        TimedAction aW3 = () -> OptimizedVectorPricingEngine.priceVectorUnrolled(s, k, r, sigma, t, z);
        TimedAction aSA = () -> OptimizedVectorPricingEngine.priceScalarAntithetic(s, k, r, sigma, t, zHalf);
        TimedAction aVA = () -> OptimizedVectorPricingEngine.priceVectorAntithetic(s, k, r, sigma, t, zHalf);

        for (int w = 0; w < warmup; w++) {
            blackhole += aSF.run() + aSD.run() + aW2.run() + aW3.run() + aSA.run() + aVA.run();
        }

        double[] sfMs = new double[ROUNDS];
        double[] sdMs = new double[ROUNDS];
        double[] w2Ms = new double[ROUNDS];
        double[] w3Ms = new double[ROUNDS];
        double[] saMs = new double[ROUNDS];
        double[] vaMs = new double[ROUNDS];

        for (int round = 0; round < ROUNDS; round++) {
            if (round % 2 == 0) {
                sfMs[round] = timeAvgMs(aSF, iters);
                sdMs[round] = timeAvgMs(aSD, iters);
                w2Ms[round] = timeAvgMs(aW2, iters);
                w3Ms[round] = timeAvgMs(aW3, iters);
                saMs[round] = timeAvgMs(aSA, iters);
                vaMs[round] = timeAvgMs(aVA, iters);
            } else {
                vaMs[round] = timeAvgMs(aVA, iters);
                saMs[round] = timeAvgMs(aSA, iters);
                w3Ms[round] = timeAvgMs(aW3, iters);
                w2Ms[round] = timeAvgMs(aW2, iters);
                sdMs[round] = timeAvgMs(aSD, iters);
                sfMs[round] = timeAvgMs(aSF, iters);
            }
        }

        double sfMed = median(sfMs);
        double sdMed = median(sdMs);
        double w2Med = median(w2Ms);
        double w3Med = median(w3Ms);
        double saMed = median(saMs);
        double vaMed = median(vaMs);

        double antiSims = zHalf.length * 2.0;

        System.out.printf(Locale.US,
                "  KERNEL (median) | sf=%7.4f ms | sd=%7.4f ms | W2=%7.4f ms | W3=%7.4f ms | W3/sf=%5.2fx | W3/sd=%5.2fx | W3/W2=%4.2fx%n",
                sfMed, sdMed, w2Med, w3Med, sfMed / w3Med, sdMed / w3Med, w2Med / w3Med);
        System.out.printf(Locale.US,
                "  KERNEL (mean)   | sf=%7.4f ms | sd=%7.4f ms | W2=%7.4f ms | W3=%7.4f ms | W3(median)=%6.1f Msims/s%n",
                mean(sfMs), mean(sdMs), mean(w2Ms), mean(w3Ms), (size / (w3Med / 1000.0)) / 1_000_000.0);
        System.out.printf(Locale.US,
                "  KERNEL ANTI     | scalarA=%7.4f ms | vecA=%7.4f ms | vecA/scalarA=%5.2fx | vecA/sf=%5.2fx | vecA=%6.1f Msims/s%n",
                saMed, vaMed, saMed / vaMed, sfMed / vaMed, (antiSims / (vaMed / 1000.0)) / 1_000_000.0);
    }

    private static void benchmarkEndToEnd(
            int size,
            int warmup,
            int iters,
            OptionParameters option,
            VectorPricingEngine w2Engine,
            OptimizedVectorPricingEngine w3Engine,
            boolean includeFinanceMonteCarlo) {

        TimedAction aW2 = () -> w2Engine.calculateCallPrice(option, size);
        TimedAction aW3Std = () -> w3Engine.calculateCallPriceStandard(option, size);
        TimedAction aW3Anti = () -> w3Engine.calculateCallPrice(option, size);
        TimedAction aMC = includeFinanceMonteCarlo
                ? () -> MonteCarlo.calculateCallPrice(option, size)
                : null;

        for (int w = 0; w < warmup; w++) {
            blackhole += aW2.run() + aW3Std.run() + aW3Anti.run();
            if (aMC != null) {
                blackhole += aMC.run();
            }
        }

        double[] w2Ms = new double[ROUNDS];
        double[] w3StdMs = new double[ROUNDS];
        double[] w3AntiMs = new double[ROUNDS];
        double[] mcMs = includeFinanceMonteCarlo ? new double[ROUNDS] : null;

        for (int r = 0; r < ROUNDS; r++) {
            if (r % 2 == 0) {
                if (aMC != null) {
                    mcMs[r] = timeAvgMs(aMC, iters);
                }
                w2Ms[r] = timeAvgMs(aW2, iters);
                w3StdMs[r] = timeAvgMs(aW3Std, iters);
                w3AntiMs[r] = timeAvgMs(aW3Anti, iters);
            } else {
                w3AntiMs[r] = timeAvgMs(aW3Anti, iters);
                w3StdMs[r] = timeAvgMs(aW3Std, iters);
                w2Ms[r] = timeAvgMs(aW2, iters);
                if (aMC != null) {
                    mcMs[r] = timeAvgMs(aMC, iters);
                }
            }
        }

        double w2Med = median(w2Ms);
        double w3StdMed = median(w3StdMs);
        double w3AntiMed = median(w3AntiMs);

        if (aMC != null) {
            double mcMed = median(mcMs);
            System.out.printf(Locale.US,
                    "  E2E (+RNG)      | MC=%7.3f ms | W2=%7.3f ms (%4.2fx) | W3Std=%7.3f ms (%4.2fx) | W3Anti=%7.3f ms (%4.2fx vs MC, %4.2fx vs W2)%n",
                    mcMed, w2Med, mcMed / w2Med, w3StdMed, mcMed / w3StdMed,
                    w3AntiMed, mcMed / w3AntiMed, w2Med / w3AntiMed);
        } else {
            System.out.printf(Locale.US,
                    "  E2E (+RNG)      | MC=skipped  | W2=%7.3f ms | W3Std=%7.3f ms | W3Anti=%7.3f ms (%4.2fx vs W2)%n",
                    w2Med, w3StdMed, w3AntiMed, w2Med / w3AntiMed);
        }
    }

    private static double timeAvgMs(TimedAction action, int iterations) {
        long start = System.nanoTime();
        for (int i = 0; i < iterations; i++) {
            blackhole += action.run();
        }
        long end = System.nanoTime();
        return (end - start) / 1_000_000.0 / iterations;
    }

    private static float[] createVariedFloats(int size, long seed, float min, float span) {
        Random random = new Random(seed);
        float[] values = new float[size];
        for (int i = 0; i < size; i++) {
            values[i] = min + random.nextFloat() * span;
        }
        return values;
    }

    private static double median(double[] values) {
        double[] copy = Arrays.copyOf(values, values.length);
        Arrays.sort(copy);
        int mid = copy.length / 2;
        return copy.length % 2 == 0 ? (copy[mid - 1] + copy[mid]) / 2.0 : copy[mid];
    }

    private static double mean(double[] values) {
        double sum = 0.0;
        for (double v : values) {
            sum += v;
        }
        return sum / values.length;
    }
}

