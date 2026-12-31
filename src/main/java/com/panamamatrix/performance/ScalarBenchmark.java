package com.panamamatrix.performance;

public class ScalarBenchmark {

    public static void add(float[] a, float[] b, float[] result) {

        if (a.length != b.length || a.length != result.length) {
            throw new IllegalArgumentException(
                "Array lengths must be equal."
            );
        }

        for (int i = 0; i < a.length; i++) {
            result[i] = a[i] + b[i];
        }
    }

    public static void multiply(float[] a, float[] b, float[] result) {

        if (a.length != b.length || a.length != result.length) {
            throw new IllegalArgumentException(
                "Array lengths must be equal."
            );
        }

        // Process one element at a time (scalar loop)
        for (int i = 0; i < a.length; i++) {
            result[i] = a[i] * b[i];
        }
    }

    public static void subtract(float[] a, float[] b, float[] result) {
        validateSameLength(a, b, result);

        for (int i = 0; i < a.length; i++) {
            result[i] = a[i] - b[i];
        }
    }

    public static void fma(float[] a, float[] b, float[] c, float[] result) {
        if (a == null || b == null || c == null || result == null) {
            throw new IllegalArgumentException("Input and result arrays must not be null.");
        }
        if (a.length != b.length || a.length != c.length || a.length != result.length) {
            throw new IllegalArgumentException("Array lengths must be equal.");
        }

        // Single-rounded fused multiply-add (a * b + c), matching FloatVector.fma
        for (int i = 0; i < a.length; i++) {
            result[i] = Math.fma(a[i], b[i], c[i]);
        }
    }

    public static void max(float[] a, float[] b, float[] result) {
        validateSameLength(a, b, result);

        for (int i = 0; i < a.length; i++) {
            result[i] = Math.max(a[i], b[i]);
        }
    }

    public static float sum(float[] a) {
        if (a == null) {
            throw new IllegalArgumentException("Input array must not be null.");
        }

        float total = 0.0f;
        for (int i = 0; i < a.length; i++) {
            total += a[i];
        }
        return total;
    }

    public static double sumDouble(float[] a) {
        if (a == null) {
            throw new IllegalArgumentException("Input array must not be null.");
        }

        double total = 0.0;
        for (int i = 0; i < a.length; i++) {
            total += a[i];
        }
        return total;
    }

    public static void callPayoff(float[] spotPrices, float strike, float[] result) {
        if (spotPrices == null || result == null) {
            throw new IllegalArgumentException("Input and result arrays must not be null.");
        }
        if (spotPrices.length != result.length) {
            throw new IllegalArgumentException("Array lengths must be equal.");
        }

        for (int i = 0; i < spotPrices.length; i++) {
            result[i] = Math.max(spotPrices[i] - strike, 0.0f);
        }
    }

    private static void validateSameLength(float[] a, float[] b, float[] result) {
        if (a == null || b == null || result == null) {
            throw new IllegalArgumentException("Input and result arrays must not be null.");
        }
        if (a.length != b.length || a.length != result.length) {
            throw new IllegalArgumentException("Array lengths must be equal.");
        }
    }
}
