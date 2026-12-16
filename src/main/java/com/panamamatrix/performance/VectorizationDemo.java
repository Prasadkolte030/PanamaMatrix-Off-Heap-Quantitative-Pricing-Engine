package com.panamamatrix.performance;

import java.util.Arrays;

public class VectorizationDemo {

    public static void main(String[] args) {

        int size = 1_000_000;

        float[] a = new float[size];
        float[] b = new float[size];

        float[] scalarResult = new float[size];
        float[] vectorResult = new float[size];

        Arrays.fill(a, 10.5f);
        Arrays.fill(b, 20.5f);

        // Warm-up
        ScalarBenchmark.add(a, b, scalarResult);
        VectorBenchmark.add(a, b, vectorResult);

        // Scalar benchmark
        long scalarStart = System.nanoTime();

        for (int i = 0; i < 10; i++) {
            ScalarBenchmark.add(a, b, scalarResult);
        }

        long scalarEnd = System.nanoTime();

        // Vector benchmark
        long vectorStart = System.nanoTime();

        for (int i = 0; i < 10; i++) {
            VectorBenchmark.add(a, b, vectorResult);
        }

        long vectorEnd = System.nanoTime();

        double scalarTime =
                (scalarEnd - scalarStart) / 1_000_000.0;

        double vectorTime =
                (vectorEnd - vectorStart) / 1_000_000.0;

        System.out.println("PANAMAMATRIX SIMD BENCHMARK");
        System.out.println("---------------------------");

        System.out.println("Array Size: " + size);
        System.out.println("Scalar Time: " + scalarTime + " ms");
        System.out.println("Vector Time: " + vectorTime + " ms");

        System.out.println("Scalar Result: " + scalarResult[0]);
        System.out.println("Vector Result: " + vectorResult[0]);

        System.out.println(
            "Results Match: " +
            Arrays.equals(scalarResult, vectorResult)
        );

        System.out.println(
            "Speedup: " + (scalarTime / vectorTime) + "x"
        );
    }
}

