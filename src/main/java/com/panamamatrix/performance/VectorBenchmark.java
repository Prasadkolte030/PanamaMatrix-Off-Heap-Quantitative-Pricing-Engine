package com.panamamatrix.performance;

import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.VectorOperators;
import jdk.incubator.vector.VectorSpecies;

public class VectorBenchmark {

    private static final VectorSpecies<Float> SPECIES = FloatVector.SPECIES_256;

    public static void add(float[] a, float[] b, float[] result) {

        if (a.length != b.length || a.length != result.length) {
            throw new IllegalArgumentException(
                    "Array lengths must be equal.");
        }

        int i = 0;
        int upperBound = SPECIES.loopBound(a.length);

        // Process multiple values using SIMD
        for (; i < upperBound; i += SPECIES.length()) {

            FloatVector va = FloatVector.fromArray(SPECIES, a, i);
            FloatVector vb = FloatVector.fromArray(SPECIES, b, i);

            FloatVector vr = va.add(vb);

            vr.intoArray(result, i);
        }

        // Process remaining elements
        for (; i < a.length; i++) {
            result[i] = a[i] + b[i];
        }
    }

    public static void multiply(float[] a, float[] b, float[] result) {

        if (a.length != b.length || a.length != result.length) {
            throw new IllegalArgumentException(
                    "Array lengths must be equal.");
        }

        int i = 0;
        int upperBound = SPECIES.loopBound(a.length);

        // Process multiple values using SIMD (8 floats per 256-bit vector)
        for (; i < upperBound; i += SPECIES.length()) {

            FloatVector va = FloatVector.fromArray(SPECIES, a, i);
            FloatVector vb = FloatVector.fromArray(SPECIES, b, i);

            FloatVector vr = va.mul(vb);

            vr.intoArray(result, i);
        }

        // Process remaining elements that do not fill a full vector
        for (; i < a.length; i++) {
            result[i] = a[i] * b[i];
        }
    }

    public static int getLaneCount() {
        return SPECIES.length();
    }

    public static int getSpeciesBitSize() {
        return SPECIES.vectorBitSize();
    }

    public static VectorSpecies<Float> getPreferredSpecies() {
        return FloatVector.SPECIES_PREFERRED;
    }

    public static void subtract(float[] a, float[] b, float[] result) {
        validateSameLength(a, b, result);

        int i = 0;
        int upperBound = SPECIES.loopBound(a.length);

        for (; i < upperBound; i += SPECIES.length()) {
            FloatVector va = FloatVector.fromArray(SPECIES, a, i);
            FloatVector vb = FloatVector.fromArray(SPECIES, b, i);
            va.sub(vb).intoArray(result, i);
        }

        // Process remaining elements
        for (; i < a.length; i++) {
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

        int i = 0;
        int upperBound = SPECIES.loopBound(a.length);

        // Process 8 fused multiply-add ops (a * b + c) per vector step
        for (; i < upperBound; i += SPECIES.length()) {
            FloatVector va = FloatVector.fromArray(SPECIES, a, i);
            FloatVector vb = FloatVector.fromArray(SPECIES, b, i);
            FloatVector vc = FloatVector.fromArray(SPECIES, c, i);
            va.fma(vb, vc).intoArray(result, i);
        }

        // Process remaining elements
        for (; i < a.length; i++) {
            result[i] = Math.fma(a[i], b[i], c[i]);
        }
    }

    public static void max(float[] a, float[] b, float[] result) {
        validateSameLength(a, b, result);

        int i = 0;
        int upperBound = SPECIES.loopBound(a.length);

        for (; i < upperBound; i += SPECIES.length()) {
            FloatVector va = FloatVector.fromArray(SPECIES, a, i);
            FloatVector vb = FloatVector.fromArray(SPECIES, b, i);
            va.max(vb).intoArray(result, i);
        }

        // Process remaining elements
        for (; i < a.length; i++) {
            result[i] = Math.max(a[i], b[i]);
        }
    }

    public static float sum(float[] a) {
        if (a == null) {
            throw new IllegalArgumentException("Input array must not be null.");
        }

        int i = 0;
        int upperBound = SPECIES.loopBound(a.length);

        FloatVector vSum = FloatVector.zero(SPECIES);
        for (; i < upperBound; i += SPECIES.length()) {
            FloatVector va = FloatVector.fromArray(SPECIES, a, i);
            vSum = vSum.add(va);
        }

        float total = vSum.reduceLanes(VectorOperators.ADD);

        // Process remaining elements
        for (; i < a.length; i++) {
            total += a[i];
        }
        return total;
    }

    public static double sumDouble(float[] a) {
        if (a == null) {
            throw new IllegalArgumentException("Input array must not be null.");
        }

        // Periodically flush lane sums into a double accumulator to reduce float
        // rounding drift
        final int flushStride = SPECIES.length() * 256; // 2,048 floats per flush
        int i = 0;
        int upperBound = SPECIES.loopBound(a.length);
        double total = 0.0;

        while (i < upperBound) {
            int chunkEnd = Math.min(i + flushStride, upperBound);
            FloatVector vSum = FloatVector.zero(SPECIES);
            for (; i < chunkEnd; i += SPECIES.length()) {
                FloatVector va = FloatVector.fromArray(SPECIES, a, i);
                vSum = vSum.add(va);
            }
            total += vSum.reduceLanes(VectorOperators.ADD);
        }

        // Process remaining elements
        for (; i < a.length; i++) {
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

        int i = 0;
        int upperBound = SPECIES.loopBound(spotPrices.length);

        FloatVector vStrike = FloatVector.broadcast(SPECIES, strike);
        FloatVector vZero = FloatVector.zero(SPECIES);

        for (; i < upperBound; i += SPECIES.length()) {
            FloatVector vSpot = FloatVector.fromArray(SPECIES, spotPrices, i);
            vSpot.sub(vStrike).max(vZero).intoArray(result, i);
        }

        // Process remaining elements
        for (; i < spotPrices.length; i++) {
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
