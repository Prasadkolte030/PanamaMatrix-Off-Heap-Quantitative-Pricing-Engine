package com.panamamatrix.performance;

import java.util.Arrays;
import java.util.Locale;
import java.util.Random;

public class VectorizationDemo {

    private static final int ROUNDS = 7;

    // Prevents the JIT compiler from optimizing away computed values
    private static double blackhole = 0.0;

    @FunctionalInterface
    private interface ArrayOperation {
        void apply(float[] a, float[] b, float[] result);
    }

    public static void main(String[] args) {

        int[] sizes = { 10_000, 100_000, 1_000_003 };
        int[] warmupIterations = { 500, 200, 50 };
        int[] iterationsPerRound = { 500, 200, 30 };

        System.out.println("============================================================");
        System.out.println("        PANAMAMATRIX SIMD BENCHMARK (JAVA VECTOR API)");
        System.out.println("============================================================");
        System.out.println("Java Version      : " + System.getProperty("java.version"));
        System.out.println("OS / Arch         : " + System.getProperty("os.name")
                + " (" + System.getProperty("os.arch") + ")");
        System.out.println("Configured Species: FloatVector.SPECIES_256 ("
                + VectorBenchmark.getSpeciesBitSize() + " bits, "
                + VectorBenchmark.getLaneCount() + " floats/vector)");
        System.out.println("Preferred Species : " + VectorBenchmark.getPreferredSpecies()
                + " (" + VectorBenchmark.getPreferredSpecies().length() + " floats/vector)");
        System.out.println("Rounds per Test   : " + ROUNDS + " (alternating scalar/vector order)");
        System.out.println();

        for (int idx = 0; idx < sizes.length; idx++) {
            int size = sizes[idx];
            int warmup = warmupIterations[idx];
            int iters = iterationsPerRound[idx];
            int remainder = size % VectorBenchmark.getLaneCount();

            float[] a = createVariedArray(size, 42L);
            float[] b = createVariedArray(size, 99L);

            System.out.println("------------------------------------------------------------");
            System.out.printf(Locale.US,
                    "Array Size: %,d floats (tail remainder: %d) | Warm-up: %d | Timed: %d x %d iters%n",
                    size, remainder, warmup, ROUNDS, iters);
            System.out.println("------------------------------------------------------------");

            runComparison("Addition", a, b,
                    ScalarBenchmark::add,
                    VectorBenchmark::add,
                    warmup, iters);

            runComparison("Multiplication", a, b,
                    ScalarBenchmark::multiply,
                    VectorBenchmark::multiply,
                    warmup, iters);

            System.out.println();
        }

        System.out.printf(Locale.US, "Benchmark Checksum (ignore value): %.4f%n", blackhole);
        System.out.println("============================================================");
        System.out.println("Note: Modern HotSpot C2 can auto-vectorize simple scalar");
        System.out.println("loops too, and large arrays can be limited by RAM bandwidth.");
        System.out.println("Always judge SIMD performance from measured numbers.");
        System.out.println("============================================================");
    }

    private static float[] createVariedArray(int size, long seed) {
        Random random = new Random(seed);
        float[] values = new float[size];
        for (int i = 0; i < size; i++) {
            values[i] = 1.0f + random.nextFloat() * 100.0f;
        }
        return values;
    }

    private static void runComparison(
            String operationName,
            float[] a,
            float[] b,
            ArrayOperation scalarOp,
            ArrayOperation vectorOp,
            int warmup,
            int iterations) {

        float[] scalarResult = new float[a.length];
        float[] vectorResult = new float[a.length];

        // 1. Warm-up phase so the JVM JIT compiler optimizes both methods
        for (int w = 0; w < warmup; w++) {
            scalarOp.apply(a, b, scalarResult);
            vectorOp.apply(a, b, vectorResult);
            blackhole += scalarResult[w % a.length] + vectorResult[w % a.length];
        }

        // Verify correctness before benchmarking
        scalarOp.apply(a, b, scalarResult);
        vectorOp.apply(a, b, vectorResult);
        boolean exactMatch = Arrays.equals(scalarResult, vectorResult);

        // 2. Repeated timed rounds (alternating order reduces bias)
        double[] scalarTimesMs = new double[ROUNDS];
        double[] vectorTimesMs = new double[ROUNDS];

        for (int round = 0; round < ROUNDS; round++) {
            if (round % 2 == 0) {
                scalarTimesMs[round] = measureAverageMs(scalarOp, a, b, scalarResult, iterations);
                vectorTimesMs[round] = measureAverageMs(vectorOp, a, b, vectorResult, iterations);
            } else {
                vectorTimesMs[round] = measureAverageMs(vectorOp, a, b, vectorResult, iterations);
                scalarTimesMs[round] = measureAverageMs(scalarOp, a, b, scalarResult, iterations);
            }
        }

        double scalarMedian = median(scalarTimesMs);
        double vectorMedian = median(vectorTimesMs);
        double scalarMean = mean(scalarTimesMs);
        double vectorMean = mean(vectorTimesMs);
        double medianSpeedup = scalarMedian / vectorMedian;

        System.out.printf(Locale.US, "Operation: %s%n", operationName);
        System.out.printf(Locale.US, "  Results Match : %s (sample [0]: %.6f vs %.6f)%n",
                exactMatch, scalarResult[0], vectorResult[0]);
        System.out.printf(Locale.US, "  Scalar (per call): median = %.5f ms | mean = %.5f ms%n",
                scalarMedian, scalarMean);
        System.out.printf(Locale.US, "  Vector (per call): median = %.5f ms | mean = %.5f ms%n",
                vectorMedian, vectorMean);
        System.out.printf(Locale.US, "  Speedup (median) : %.3fx (%s)%n",
                medianSpeedup, describeRatio(medianSpeedup));
    }

    private static double measureAverageMs(
            ArrayOperation op,
            float[] a,
            float[] b,
            float[] result,
            int iterations) {

        long start = System.nanoTime();
        for (int i = 0; i < iterations; i++) {
            op.apply(a, b, result);
            blackhole += result[i % result.length];
        }
        long end = System.nanoTime();

        return (end - start) / 1_000_000.0 / iterations;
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

    private static double mean(double[] values) {
        double sum = 0.0;
        for (double v : values) {
            sum += v;
        }
        return sum / values.length;
    }

    private static String describeRatio(double speedup) {
        if (speedup > 1.05) {
            return "vector faster";
        } else if (speedup < 0.95) {
            return "scalar faster";
        }
        return "roughly equal";
    }
}
