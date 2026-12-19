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
}
