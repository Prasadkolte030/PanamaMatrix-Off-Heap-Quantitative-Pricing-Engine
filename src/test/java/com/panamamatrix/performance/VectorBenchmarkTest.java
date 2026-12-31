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

        // 5. Week 2 operations: subtract, fma, max, sum, sumDouble, callPayoff
        System.out.println();
        System.out.println("--- WEEK 2 OPERATIONS TESTS ---");
        for (int size : testSizes) {
            testWeek2SizeMatch(size);
        }
        testWeek2KnownValues();
        testWeek2NullAndMismatchHandling();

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

    private static void testWeek2SizeMatch(int size) {
        Random random = new Random(5678L + size);
        float[] a = new float[size];
        float[] b = new float[size];
        float[] c = new float[size];

        for (int i = 0; i < size; i++) {
            a[i] = (random.nextFloat() - 0.5f) * 200.0f;
            b[i] = (random.nextFloat() - 0.5f) * 200.0f;
            c[i] = (random.nextFloat() - 0.5f) * 50.0f;
        }

        float[] sSub = new float[size];
        float[] vSub = new float[size];
        ScalarBenchmark.subtract(a, b, sSub);
        VectorBenchmark.subtract(a, b, vSub);
        assertCondition("subtract matches for size " + size + " (rem " + (size % 8) + ")",
                Arrays.equals(sSub, vSub), firstMismatch(sSub, vSub));

        float[] sFma = new float[size];
        float[] vFma = new float[size];
        ScalarBenchmark.fma(a, b, c, sFma);
        VectorBenchmark.fma(a, b, c, vFma);
        double fmaMaxRel = maxRelativeDiff(sFma, vFma);
        assertCondition("fma matches (tol 1e-6 rel) for size " + size + " (rem " + (size % 8) + ")",
                fmaMaxRel <= 1e-6, "maxRelDiff=" + fmaMaxRel);

        float[] sMax = new float[size];
        float[] vMax = new float[size];
        ScalarBenchmark.max(a, b, sMax);
        VectorBenchmark.max(a, b, vMax);
        assertCondition("max matches for size " + size + " (rem " + (size % 8) + ")",
                Arrays.equals(sMax, vMax), firstMismatch(sMax, vMax));

        float sSum = ScalarBenchmark.sum(a);
        float vSum = VectorBenchmark.sum(a);
        double sumRef = ScalarBenchmark.sumDouble(a);
        double vSumDouble = VectorBenchmark.sumDouble(a);
        double sumTol = Math.max(1e-4, Math.abs(sumRef) * 1e-4 + size * 1e-5);
        double sumDoubleTol = Math.max(1e-4, Math.abs(sumRef) * 1e-5 + size * 1e-6);
        assertCondition("sum (float) matches within tol for size " + size,
                Math.abs((double) sSum - (double) vSum) <= sumTol,
                "scalar=" + sSum + ", vector=" + vSum + ", ref=" + sumRef);
        assertCondition("sumDouble matches ref within tol for size " + size,
                Math.abs(sumRef - vSumDouble) <= sumDoubleTol,
                "scalarDouble=" + sumRef + ", vectorDouble=" + vSumDouble);

        float strike = 10.5f;
        float[] sPay = new float[size];
        float[] vPay = new float[size];
        ScalarBenchmark.callPayoff(a, strike, sPay);
        VectorBenchmark.callPayoff(a, strike, vPay);
        assertCondition("callPayoff matches for size " + size + " (rem " + (size % 8) + ")",
                Arrays.equals(sPay, vPay), firstMismatch(sPay, vPay));
    }

    private static void testWeek2KnownValues() {
        float[] a = { 1f, -2f, 3f, 4f, -5f, 6f, 7f, 8f, 9f, 10f };
        float[] b = { 10f, 5f, 3f, 1f, -10f, 2f, 0f, 8f, -1f, 4f };
        float[] c = { 0.5f, 1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f, 9f };

        float[] expectedSub = { -9f, -7f, 0f, 3f, 5f, 4f, 7f, 0f, 10f, 6f };
        float[] expectedFma = { 10.5f, -9f, 11f, 7f, 54f, 17f, 6f, 71f, -1f, 49f };
        float[] expectedMax = { 10f, 5f, 3f, 4f, -5f, 6f, 7f, 8f, 9f, 10f };
        float[] expectedPay = { 0f, 0f, 0f, 0f, 0f, 1f, 2f, 3f, 4f, 5f };

        float[] out = new float[a.length];

        VectorBenchmark.subtract(a, b, out);
        assertCondition("known values: VectorBenchmark.subtract",
                Arrays.equals(expectedSub, out), firstMismatch(expectedSub, out));

        VectorBenchmark.fma(a, b, c, out);
        assertCondition("known values: VectorBenchmark.fma",
                Arrays.equals(expectedFma, out), firstMismatch(expectedFma, out));

        VectorBenchmark.max(a, b, out);
        assertCondition("known values: VectorBenchmark.max",
                Arrays.equals(expectedMax, out), firstMismatch(expectedMax, out));

        assertCondition("known values: VectorBenchmark.sum == 41.0f",
                VectorBenchmark.sum(a) == 41.0f, "got " + VectorBenchmark.sum(a));

        assertCondition("known values: VectorBenchmark.sumDouble == 41.0",
                VectorBenchmark.sumDouble(a) == 41.0, "got " + VectorBenchmark.sumDouble(a));

        VectorBenchmark.callPayoff(a, 5.0f, out);
        assertCondition("known values: VectorBenchmark.callPayoff",
                Arrays.equals(expectedPay, out), firstMismatch(expectedPay, out));
    }

    private static void testWeek2NullAndMismatchHandling() {
        float[] len4 = { 1f, 2f, 3f, 4f };
        float[] len3 = { 1f, 2f, 3f };
        float[] out4 = new float[4];

        // Null checks
        assertThrowsIllegalArg("ScalarBenchmark.subtract (null)", () -> ScalarBenchmark.subtract(null, len4, out4));
        assertThrowsIllegalArg("VectorBenchmark.subtract (null)", () -> VectorBenchmark.subtract(len4, null, out4));
        assertThrowsIllegalArg("ScalarBenchmark.fma (null)", () -> ScalarBenchmark.fma(len4, len4, null, out4));
        assertThrowsIllegalArg("VectorBenchmark.fma (null)", () -> VectorBenchmark.fma(len4, len4, len4, null));
        assertThrowsIllegalArg("ScalarBenchmark.max (null)", () -> ScalarBenchmark.max(null, len4, out4));
        assertThrowsIllegalArg("VectorBenchmark.max (null)", () -> VectorBenchmark.max(len4, null, out4));
        assertThrowsIllegalArg("ScalarBenchmark.sum (null)", () -> ScalarBenchmark.sum(null));
        assertThrowsIllegalArg("VectorBenchmark.sum (null)", () -> VectorBenchmark.sum(null));
        assertThrowsIllegalArg("ScalarBenchmark.sumDouble (null)", () -> ScalarBenchmark.sumDouble(null));
        assertThrowsIllegalArg("VectorBenchmark.sumDouble (null)", () -> VectorBenchmark.sumDouble(null));
        assertThrowsIllegalArg("ScalarBenchmark.callPayoff (null)", () -> ScalarBenchmark.callPayoff(null, 5f, out4));
        assertThrowsIllegalArg("VectorBenchmark.callPayoff (null)", () -> VectorBenchmark.callPayoff(len4, 5f, null));

        // Mismatch checks
        assertThrowsIllegalArg("ScalarBenchmark.subtract (mismatch)", () -> ScalarBenchmark.subtract(len4, len3, out4));
        assertThrowsIllegalArg("VectorBenchmark.subtract (mismatch)", () -> VectorBenchmark.subtract(len4, len3, out4));
        assertThrowsIllegalArg("ScalarBenchmark.fma (mismatch)", () -> ScalarBenchmark.fma(len4, len4, len3, out4));
        assertThrowsIllegalArg("VectorBenchmark.fma (mismatch)", () -> VectorBenchmark.fma(len4, len4, len3, out4));
        assertThrowsIllegalArg("ScalarBenchmark.max (mismatch)", () -> ScalarBenchmark.max(len4, len3, out4));
        assertThrowsIllegalArg("VectorBenchmark.max (mismatch)", () -> VectorBenchmark.max(len4, len3, out4));
        assertThrowsIllegalArg("ScalarBenchmark.callPayoff (mismatch)", () -> ScalarBenchmark.callPayoff(len3, 5f, out4));
        assertThrowsIllegalArg("VectorBenchmark.callPayoff (mismatch)", () -> VectorBenchmark.callPayoff(len3, 5f, out4));
    }

    private static double maxRelativeDiff(float[] expected, float[] actual) {
        double maxRel = 0.0;
        for (int i = 0; i < expected.length; i++) {
            double absDiff = Math.abs((double) expected[i] - (double) actual[i]);
            double scale = Math.max(1.0, Math.abs((double) expected[i]));
            maxRel = Math.max(maxRel, absDiff / scale);
        }
        return maxRel;
    }
}

