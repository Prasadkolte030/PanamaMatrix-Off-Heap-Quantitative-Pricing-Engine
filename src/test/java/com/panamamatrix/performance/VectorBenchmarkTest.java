package com.panamamatrix.performance;

import java.util.Arrays;
import java.util.Random;

/**
 * Standalone verification tests for ScalarBenchmark and VectorBenchmark.
 * Run with: java --add-modules jdk.incubator.vector com.panamamatrix.performance.VectorBenchmarkTest
 */
public class VectorBenchmarkTest {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {

        System.out.println("============================================================");
        System.out.println("   PANAMAMATRIX SIMD VERIFICATION TESTS (STANDALONE)");
        System.out.println("============================================================");
        System.out.println("Species: FloatVector.SPECIES_256 ("
                + VectorBenchmark.getLaneCount() + " floats/vector)");
        System.out.println();

        // 1. Arbitrary sizes: empty, smaller than 8, exact multiples of 8, and remainders
        int[] testSizes = {
            0, 1, 2, 3, 7, 8, 9, 15, 16, 17, 63, 64, 65, 1_003, 100_007, 1_000_003
        };

        for (int size : testSizes) {
            testSizeMatch(size);
        }

        // 2. Known values (hand-checked results for both add and multiply)
        testKnownValues();

        // 3. Edge values (zeros, negatives, decimals, large & small finite numbers)
        testEdgeValues();

        // 4. Error handling for mismatched array lengths
        testMismatchedLengths();

        System.out.println();
        System.out.println("------------------------------------------------------------");
        System.out.println("TOTAL PASSED: " + passed + " | TOTAL FAILED: " + failed);
        System.out.println("------------------------------------------------------------");

        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void testSizeMatch(int size) {
        Random random = new Random(1234L + size);
        float[] a = new float[size];
        float[] b = new float[size];

        for (int i = 0; i < size; i++) {
            a[i] = (random.nextFloat() - 0.5f) * 200.0f;
            b[i] = (random.nextFloat() - 0.5f) * 200.0f;
        }

        float[] scalarAdd = new float[size];
        float[] vectorAdd = new float[size];
        ScalarBenchmark.add(a, b, scalarAdd);
        VectorBenchmark.add(a, b, vectorAdd);
        assertCondition(
            "add matches for size " + size + " (rem " + (size % 8) + ")",
            Arrays.equals(scalarAdd, vectorAdd),
            firstMismatch(scalarAdd, vectorAdd)
        );

        float[] scalarMul = new float[size];
        float[] vectorMul = new float[size];
        ScalarBenchmark.multiply(a, b, scalarMul);
        VectorBenchmark.multiply(a, b, vectorMul);
        assertCondition(
            "multiply matches for size " + size + " (rem " + (size % 8) + ")",
            Arrays.equals(scalarMul, vectorMul),
            firstMismatch(scalarMul, vectorMul)
        );
    }

    private static void testKnownValues() {
        float[] a = { 1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f, 9f, 10f };
        float[] b = { 10f, 20f, 30f, 40f, 50f, 60f, 70f, 80f, 90f, 100f };
        float[] expectedAdd = { 11f, 22f, 33f, 44f, 55f, 66f, 77f, 88f, 99f, 110f };
        float[] expectedMul = { 10f, 40f, 90f, 160f, 250f, 360f, 490f, 640f, 810f, 1000f };

        float[] sAdd = new float[a.length];
        float[] vAdd = new float[a.length];
        float[] sMul = new float[a.length];
        float[] vMul = new float[a.length];

        ScalarBenchmark.add(a, b, sAdd);
        VectorBenchmark.add(a, b, vAdd);
        ScalarBenchmark.multiply(a, b, sMul);
        VectorBenchmark.multiply(a, b, vMul);

        assertCondition("known values: ScalarBenchmark.add",
                Arrays.equals(expectedAdd, sAdd), firstMismatch(expectedAdd, sAdd));
        assertCondition("known values: VectorBenchmark.add",
                Arrays.equals(expectedAdd, vAdd), firstMismatch(expectedAdd, vAdd));
        assertCondition("known values: ScalarBenchmark.multiply",
                Arrays.equals(expectedMul, sMul), firstMismatch(expectedMul, sMul));
        assertCondition("known values: VectorBenchmark.multiply",
                Arrays.equals(expectedMul, vMul), firstMismatch(expectedMul, vMul));
    }

    private static void testEdgeValues() {
        float[] a = {
            0.0f, -0.0f, -5.25f, 12.5f, 1e-6f, -1e6f, 3.1415927f, -100.0f,
            0.001f, -0.001f, 1000.5f
        };
        float[] b = {
            0.0f, 5.0f, -2.0f, 0.0f, 1e6f, -1e-6f, 2.0f, 0.5f,
            -1000.0f, 1000.0f, 0.25f
        };

        float[] sAdd = new float[a.length];
        float[] vAdd = new float[a.length];
        float[] sMul = new float[a.length];
        float[] vMul = new float[a.length];

        ScalarBenchmark.add(a, b, sAdd);
        VectorBenchmark.add(a, b, vAdd);
        ScalarBenchmark.multiply(a, b, sMul);
        VectorBenchmark.multiply(a, b, vMul);

        assertCondition("edge values: add (exact IEEE-754 bit match)",
                Arrays.equals(sAdd, vAdd), firstMismatch(sAdd, vAdd));
        assertCondition("edge values: multiply (exact IEEE-754 bit match)",
                Arrays.equals(sMul, vMul), firstMismatch(sMul, vMul));
    }

    private static void testMismatchedLengths() {
        float[] len4 = { 1f, 2f, 3f, 4f };
        float[] len3 = { 1f, 2f, 3f };
        float[] out4 = new float[4];
        float[] out3 = new float[3];

        assertThrowsIllegalArg("ScalarBenchmark.add (a vs b)",
                () -> ScalarBenchmark.add(len4, len3, out4));
        assertThrowsIllegalArg("ScalarBenchmark.add (a vs result)",
                () -> ScalarBenchmark.add(len4, len4, out3));
        assertThrowsIllegalArg("VectorBenchmark.add (a vs b)",
                () -> VectorBenchmark.add(len4, len3, out4));
        assertThrowsIllegalArg("VectorBenchmark.add (a vs result)",
                () -> VectorBenchmark.add(len4, len4, out3));

        assertThrowsIllegalArg("ScalarBenchmark.multiply (a vs b)",
                () -> ScalarBenchmark.multiply(len4, len3, out4));
        assertThrowsIllegalArg("ScalarBenchmark.multiply (a vs result)",
                () -> ScalarBenchmark.multiply(len4, len4, out3));
        assertThrowsIllegalArg("VectorBenchmark.multiply (a vs b)",
                () -> VectorBenchmark.multiply(len4, len3, out4));
        assertThrowsIllegalArg("VectorBenchmark.multiply (a vs result)",
                () -> VectorBenchmark.multiply(len4, len4, out3));
    }

    private static void assertThrowsIllegalArg(String testName, Runnable action) {
        try {
            action.run();
            failed++;
            System.out.println("[FAIL] " + testName + " -> expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            passed++;
            System.out.println("[PASS] " + testName + " -> threw IllegalArgumentException");
        }
    }

    private static void assertCondition(String testName, boolean condition, String detail) {
        if (condition) {
            passed++;
            System.out.println("[PASS] " + testName);
        } else {
            failed++;
            System.out.println("[FAIL] " + testName + " -> " + detail);
        }
    }

    private static String firstMismatch(float[] expected, float[] actual) {
        if (expected.length != actual.length) {
            return "length mismatch: " + expected.length + " vs " + actual.length;
        }
        for (int i = 0; i < expected.length; i++) {
            if (Float.floatToIntBits(expected[i]) != Float.floatToIntBits(actual[i])) {
                return "index " + i + ": expected " + expected[i] + " but got " + actual[i];
            }
        }
        return "";
    }
}

