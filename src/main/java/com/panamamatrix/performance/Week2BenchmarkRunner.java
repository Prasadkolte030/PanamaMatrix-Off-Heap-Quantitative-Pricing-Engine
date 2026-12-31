package com.panamamatrix.performance;

import java.util.Arrays;
import java.util.Locale;
import java.util.Random;

/**
 * Fair Week 2 benchmark comparing scalar vs FloatVector.SPECIES_256 implementations
 * for both array primitives and European Call option Monte Carlo pricing.
 *
 * <p>All input arrays (including random normal draws z[]) are pre-generated outside
 * timed sections so RNG overhead is never mixed into SIMD compute measurements.</p>
 */
public class Week2BenchmarkRunner {

    private static final int ROUNDS = 5;

    // Prevents the JIT compiler from eliminating benchmarked computations
    private static double blackhole = 0.0;

    @FunctionalInterface
    private interface TimedAction {
        double run();
    }

    public static void main(String[] args) {

        int[] sizes = { 10_000, 100_000, 1_000_003 };
        // Lighter warm-up for large arrays to keep total execution time practical
        int[] opWarmup = { 150, 50, 10 };
        int[] opIters = { 150, 50, 10 };
        int[] priceWarmup = { 30, 10, 3 };
        int[] priceIters = { 25, 10, 3 };

        System.out.println("=================================================================");
        System.out.println("    PANAMAMATRIX WEEK 2 SIMD BENCHMARK (JAVA VECTOR API)");
        System.out.println("=================================================================");
        System.out.println("Java Version      : " + System.getProperty("java.version"));
        System.out.println("OS / Arch         : " + System.getProperty("os.name")
                + " (" + System.getProperty("os.arch") + ")");
        System.out.println("Configured Species: FloatVector.SPECIES_256 ("
                + VectorBenchmark.getSpeciesBitSize() + " bits, "
                + VectorBenchmark.getLaneCount() + " floats/vector)");
        System.out.println("Preferred Species : " + VectorBenchmark.getPreferredSpecies()
                + " (" + VectorBenchmark.getPreferredSpecies().length() + " floats/vector)");
        System.out.println("Timed Rounds      : " + ROUNDS + " (alternating scalar/vector order)");
        System.out.println();

        for (int idx = 0; idx < sizes.length; idx++) {
            int size = sizes[idx];
            int rem = size % VectorBenchmark.getLaneCount();

            float[] a = createVariedFloats(size, 42L, 1.0f, 100.0f);
            float[] b = createVariedFloats(size, 99L, 1.0f, 100.0f);
            float[] c = createVariedFloats(size, 123L, -50.0f, 100.0f);
            float[] z = VectorPricingEngine.generateStandardNormals(size, 42L);
            float[] scalarOut = new float[size];
            float[] vectorOut = new float[size];

            System.out.println("-----------------------------------------------------------------");
            System.out.printf(Locale.US,
                    "SIZE: %,d floats (tail remainder: %d)%n", size, rem);
            System.out.println("-----------------------------------------------------------------");

            // Part A: Array primitive benchmarks
            comparePair("add", size, opWarmup[idx], opIters[idx],
                    () -> { ScalarBenchmark.add(a, b, scalarOut); return scalarOut[0]; },
                    () -> { VectorBenchmark.add(a, b, vectorOut); return vectorOut[0]; });

            comparePair("multiply", size, opWarmup[idx], opIters[idx],
                    () -> { ScalarBenchmark.multiply(a, b, scalarOut); return scalarOut[0]; },
                    () -> { VectorBenchmark.multiply(a, b, vectorOut); return vectorOut[0]; });

            comparePair("subtract", size, opWarmup[idx], opIters[idx],
                    () -> { ScalarBenchmark.subtract(a, b, scalarOut); return scalarOut[0]; },
                    () -> { VectorBenchmark.subtract(a, b, vectorOut); return vectorOut[0]; });

            comparePair("fma", size, opWarmup[idx], opIters[idx],
                    () -> { ScalarBenchmark.fma(a, b, c, scalarOut); return scalarOut[0]; },
                    () -> { VectorBenchmark.fma(a, b, c, vectorOut); return vectorOut[0]; });

            comparePair("max", size, opWarmup[idx], opIters[idx],
                    () -> { ScalarBenchmark.max(a, b, scalarOut); return scalarOut[0]; },
                    () -> { VectorBenchmark.max(a, b, vectorOut); return vectorOut[0]; });

            comparePair("sum (float)", size, opWarmup[idx], opIters[idx],
                    () -> ScalarBenchmark.sum(a),
                    () -> VectorBenchmark.sum(a));

            comparePair("sumDouble", size, opWarmup[idx], opIters[idx],
                    () -> ScalarBenchmark.sumDouble(a),
                    () -> VectorBenchmark.sumDouble(a));

            comparePair("callPayoff", size, opWarmup[idx], opIters[idx],
                    () -> { ScalarBenchmark.callPayoff(a, 50.0f, scalarOut); return scalarOut[0]; },
                    () -> { VectorBenchmark.callPayoff(a, 50.0f, vectorOut); return vectorOut[0]; });

            // Part B: European Call Monte Carlo pricing benchmark (same pre-generated z[])
            final float fS = 100.0f, fK = 100.0f, fR = 0.05f, fSigma = 0.20f, fT = 1.0f;
            comparePricing(size, priceWarmup[idx], priceIters[idx], fS, fK, fR, fSigma, fT, z);

            System.out.println();
        }

        System.out.printf(Locale.US, "Checksum (prevents dead-code elimination): %.4f%n", blackhole);
        System.out.println("=================================================================");
    }

    private static void comparePair(
            String name,
            int size,
            int warmup,
            int iterations,
            TimedAction scalarAction,
            TimedAction vectorAction) {

        for (int w = 0; w < warmup; w++) {
            blackhole += scalarAction.run() + vectorAction.run();
        }

        double[] scalarMs = new double[ROUNDS];
        double[] vectorMs = new double[ROUNDS];

        for (int r = 0; r < ROUNDS; r++) {
            if (r % 2 == 0) {
                scalarMs[r] = timeAvgMs(scalarAction, iterations);
                vectorMs[r] = timeAvgMs(vectorAction, iterations);
            } else {
                vectorMs[r] = timeAvgMs(vectorAction, iterations);
                scalarMs[r] = timeAvgMs(scalarAction, iterations);
            }
        }

        double sMed = median(scalarMs);
        double vMed = median(vectorMs);
        double speedup = sMed / vMed;
        double vecMops = (size / (vMed / 1000.0)) / 1_000_000.0;

        System.out.printf(Locale.US,
                "  %-13s | scalar=%8.5f ms | vector=%8.5f ms | speedup=%5.3fx | vec=%7.1f M/s (%s)%n",
                name, sMed, vMed, speedup, vecMops, label(speedup));
    }

    private static void comparePricing(
            int size,
            int warmup,
            int iterations,
            float s, float k, float r, float sigma, float t,
            float[] z) {

        TimedAction scalarFloat = () -> VectorPricingEngine.priceScalar(s, k, r, sigma, t, z);
        TimedAction vectorFloat = () -> VectorPricingEngine.priceVector(s, k, r, sigma, t, z);
        TimedAction scalarDouble = () -> VectorPricingEngine.priceScalarDouble(s, k, r, sigma, t, z);

        for (int w = 0; w < warmup; w++) {
            blackhole += scalarFloat.run() + vectorFloat.run() + scalarDouble.run();
        }

        double[] sfMs = new double[ROUNDS];
        double[] vfMs = new double[ROUNDS];
        double[] sdMs = new double[ROUNDS];

        for (int round = 0; round < ROUNDS; round++) {
            if (round % 2 == 0) {
                sfMs[round] = timeAvgMs(scalarFloat, iterations);
                vfMs[round] = timeAvgMs(vectorFloat, iterations);
                sdMs[round] = timeAvgMs(scalarDouble, iterations);
            } else {
                vfMs[round] = timeAvgMs(vectorFloat, iterations);
                sdMs[round] = timeAvgMs(scalarDouble, iterations);
                sfMs[round] = timeAvgMs(scalarFloat, iterations);
            }
        }

        double sfMed = median(sfMs);
        double vfMed = median(vfMs);
        double sdMed = median(sdMs);

        double sfSpeedup = sfMed / vfMed;
        double sdSpeedup = sdMed / vfMed;
        double vfPrice = vectorFloat.run();
        double sfPrice = scalarFloat.run();
        double sdPrice = scalarDouble.run();
        double vfMsims = (size / (vfMed / 1000.0)) / 1_000_000.0;

        System.out.printf(Locale.US,
                "  %-13s | scalarF=%7.5f ms | vectorF=%7.5f ms | scalarD=%7.5f ms%n",
                "PRICING (MC)", sfMed, vfMed, sdMed);
        System.out.printf(Locale.US,
                "                | vs scalarF=%5.3fx | vs scalarD=%5.3fx | vec=%6.2f Msims/s%n",
                sfSpeedup, sdSpeedup, vfMsims);
        System.out.printf(Locale.US,
                "                | prices: vf=%.6f sf=%.6f sd=%.6f (|vf-sf|=%.2e, |vf-sd|=%.2e)%n",
                vfPrice, sfPrice, sdPrice,
                Math.abs(vfPrice - sfPrice), Math.abs(vfPrice - sdPrice));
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
        if (copy.length % 2 == 0) {
            return (copy[mid - 1] + copy[mid]) / 2.0;
        }
        return copy[mid];
    }

    private static String label(double speedup) {
        if (speedup > 1.05) {
            return "vector faster";
        }
        if (speedup < 0.95) {
            return "scalar faster";
        }
        return "roughly equal";
    }
}

