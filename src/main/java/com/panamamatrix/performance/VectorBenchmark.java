package com.panamamatrix.performance;

import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.VectorSpecies;

public class VectorBenchmark {

    private static final VectorSpecies<Float> SPECIES =
            FloatVector.SPECIES_256;

    public static void add(float[] a, float[] b, float[] result) {

        if (a.length != b.length || a.length != result.length) {
            throw new IllegalArgumentException(
                "Array lengths must be equal."
            );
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
}
