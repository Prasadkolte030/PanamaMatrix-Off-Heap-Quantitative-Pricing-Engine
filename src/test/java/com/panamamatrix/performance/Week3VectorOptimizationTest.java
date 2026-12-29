package com.panamamatrix.performance;

import com.panamamatrix.finance.BlackScholes;
import com.panamamatrix.finance.MonteCarlo;
import com.panamamatrix.finance.OptionParameters;
import com.panamamatrix.finance.PricingCalculator;

import java.util.Locale;
import java.util.Random;

/**
 * Standalone Week 3 test suite for OptimizedVectorPricingEngine covering:
 * arbitrary/unrolled sizes (mod 8 and mod 32), empty arrays, numerical accuracy,
 * antithetic variance reduction, chunk boundaries, Chan's variance stability,
 * determinism, invalid/NaN/Infinity inputs, PricingCalculator compatibility,
 * and direct comparisons against finance.MonteCarlo and finance.BlackScholes.
 */
public class Week3VectorOptimizationTest {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {

        System.out.println("=================================================================");
        System.out.println("   PANAMAMATRIX WEEK 3 SIMD OPTIMIZATION TESTS");
        System.out.println("=================================================================");

        // 1. 4-way unrolled reductions across mod-8 and mod-32 boundaries
        System.out.println("\n--- 1. UNROLLED REDUCTIONS (ARBITRARY & EMPTY SIZES) ---");
        int[] redSizes = { 0, 1, 7, 8, 9, 15, 16, 17, 31, 32, 33, 63, 64, 65, 2_047, 2_048, 2_049, 100_007, 1_000_003 };
        for (int size : redSizes) {
            testUnrolledReduction(size);
        }

        // 2. Unrolled & antithetic pricing accuracy on identical z[]
        System.out.println("\n--- 2. PRICING KERNEL ACCURACY (TAIL & IDENTICAL INPUTS) ---");
        int[] priceSizes = { 1, 7, 8, 9, 15, 16, 17, 31, 32, 33, 1_003, 100_007, 1_000_003 };
        for (int size : priceSizes) {
            testPricingKernels(size);
        }

        // 3. Chunk boundary tests (including chunkSize < 8 and non-multiple of 32)
        System.out.println("\n--- 3. CHUNK BOUNDARY TESTS ---");
        int[] chunkSizes = { 1, 5, 7, 8, 15, 31, 32, 33, 1_000 };
        OptionParameters atm = new OptionParameters(100.0, 100.0, 0.05, 0.20, 1.0);
        double refStd = new OptimizedVectorPricingEngine(42L, 16_384).calculateCallPriceStandard(atm, 10_003);
        double refAnti = new OptimizedVectorPricingEngine(42L, 16_384).calculateCallPrice(atm, 10_003);
        for (int cs : chunkSizes) {
            OptimizedVectorPricingEngine eng = new OptimizedVectorPricingEngine(42L, cs);
            double stdP = eng.calculateCallPriceStandard(atm, 10_003);
            double antiP = eng.calculateCallPrice(atm, 10_003);
            double dStd = Math.abs(stdP - refStd);
            double dAnti = Math.abs(antiP - refAnti);
            assertCondition(
                    String.format(Locale.US, "chunkSize=%4d (std diff=%.2e, anti diff=%.2e)", cs, dStd, dAnti),
                    dStd <= 1e-5 && dAnti <= 1e-5,
                    "dStd=" + dStd + ", dAnti=" + dAnti);
        }

        // 4. Repeated execution determinism (cold-vs-warm JIT tier + steady-state bit-identical)
        System.out.println("\n--- 4. DETERMINISM & REPEATED EXECUTION ---");
        OptimizedVectorPricingEngine detEng = new OptimizedVectorPricingEngine(42L, 16_384);
        double run1 = detEng.calculateCallPrice(atm, 100_003);
        double run2 = detEng.calculateCallPrice(atm, 100_003);
        double coldWarmDiff = Math.abs(run1 - run2);
        assertCondition(
                String.format(Locale.US,
                        "repeated antithetic callPrice across JIT tiers (diff=%.2e, tol 1e-6)",
                        coldWarmDiff),
                coldWarmDiff <= 1e-6,
                run1 + " vs " + run2);
        // After warm-up both calls execute the same compiled kernel and must be bit-identical
        for (int w = 0; w < 10; w++) {
            detEng.calculateCallPrice(atm, 100_003);
        }
        double warm1 = detEng.calculateCallPrice(atm, 100_003);
        double warm2 = detEng.calculateCallPrice(atm, 100_003);
        assertCondition("repeated steady-state antithetic callPrice is bit-identical",
                Double.doubleToRawLongBits(warm1) == Double.doubleToRawLongBits(warm2),
                warm1 + " vs " + warm2);

        // 5. Antithetic variance reduction & Chan's variance stability
        System.out.println("\n--- 5. VARIANCE REDUCTION & NUMERICAL STABILITY ---");
        OptimizedVectorPricingEngine.PricingStats stdStats =
                detEng.calculateCallPriceStandardWithStats(atm, 200_000);
        OptimizedVectorPricingEngine.PricingStats antiStats =
                detEng.calculateCallPriceWithStats(atm, 200_000);
        assertCondition(
                String.format(Locale.US, "antithetic SE (%.6f) < standard SE (%.6f) on ATM 200k",
                        antiStats.standardError(), stdStats.standardError()),
                antiStats.standardError() < stdStats.standardError(),
                antiStats.standardError() + " >= " + stdStats.standardError());

        // Deep-ITM, ultra-low-volatility stress test for catastrophic cancellation
        OptionParameters deepItmLowVol = new OptionParameters(1_000_000.0, 1.0, 0.05, 1e-4, 1.0);
        OptimizedVectorPricingEngine.PricingStats extremeStats =
                detEng.calculateCallPriceWithStats(deepItmLowVol, 10_000);
        double extremeBs = BlackScholes.calculateCallPrice(deepItmLowVol);
        assertCondition(
                String.format(Locale.US, "deep-ITM low-vol variance finite & >= 0 (SE=%.4f, |MC-BS|=%.4f)",
                        extremeStats.standardError(), Math.abs(extremeStats.price() - extremeBs)),
                Double.isFinite(extremeStats.standardError()) && extremeStats.standardError() >= 0.0,
                "SE=" + extremeStats.standardError());

        // Edge cases: T=0, sigma=0, simulations=1, negative risk-free rate
        OptimizedVectorPricingEngine.PricingStats oneSimStats = detEng.calculateCallPriceWithStats(atm, 1);
        assertCondition("simulations=1 returns finite price and SE=0.0",
                Double.isFinite(oneSimStats.price()) && oneSimStats.standardError() == 0.0,
                oneSimStats.toString());

        double negRatePrice = OptimizedVectorPricingEngine.priceVectorAntithetic(
                100f, 100f, -0.02f, 0.20f, 1.0f, VectorPricingEngine.generateStandardNormals(100_000, 42L));
        double negRateBs = BlackScholes.calculateCallPrice(new OptionParameters(100.0, 100.0, -0.02, 0.20, 1.0));
        assertCondition(
                String.format(Locale.US, "negative rate (r=-0.02): anti=%.5f vs BS=%.5f", negRatePrice, negRateBs),
                Math.abs(negRatePrice - negRateBs) < 0.15,
                "diff=" + Math.abs(negRatePrice - negRateBs));

        double zeroVol = detEng.calculateCallPriceWithStats(new OptionParameters(110, 100, 0.05, 0.0, 1.0), 100).price();
        double zeroVolBs = BlackScholes.calculateCallPrice(new OptionParameters(110, 100, 0.05, 0.0, 1.0));
        assertCondition("zero volatility matches Black-Scholes exactly",
                Math.abs(zeroVol - zeroVolBs) <= 1e-10,
                "diff=" + Math.abs(zeroVol - zeroVolBs));

        // 6. Direct comparison against finance.MonteCarlo & finance.BlackScholes + PricingCalculator compatibility
        System.out.println("\n--- 6. FINANCE MODULE INTEGRATION & MONTE CARLO COMPARISON ---");
        PricingCalculator calc = new OptimizedVectorPricingEngine(42L, 16_384);
        double bsAtm = BlackScholes.calculateCallPrice(atm);
        double mcAtm = MonteCarlo.calculateCallPrice(atm, 1_000_000);
        double w3Atm = calc.calculateCallPrice(atm, 1_000_000);
        OptimizedVectorPricingEngine.PricingStats w3AtmStats = detEng.calculateCallPriceWithStats(atm, 1_000_000);
        assertCondition(
                String.format(Locale.US,
                        "W3 (%.5f +/- %.5f) vs BS (%.5f) | diff=%.5f (%.2f SE) | finance.MC=%.5f",
                        w3Atm, w3AtmStats.ci95HalfWidth(), bsAtm,
                        Math.abs(w3Atm - bsAtm),
                        Math.abs(w3Atm - bsAtm) / w3AtmStats.standardError(),
                        mcAtm),
                Math.abs(w3Atm - bsAtm) <= 4.0 * w3AtmStats.standardError()
                        && Math.abs(mcAtm - bsAtm) <= 0.15,
                "w3=" + w3Atm + ", mc=" + mcAtm + ", bs=" + bsAtm);

        // 7. Invalid inputs (null, empty, NaN, Infinity, negative)
        System.out.println("\n--- 7. INVALID INPUTS (NULL, EMPTY, NaN, INFINITY) ---");
        testInvalidInputs();

        System.out.println("\n-----------------------------------------------------------------");
        System.out.println("TOTAL PASSED: " + passed + " | TOTAL FAILED: " + failed);
        System.out.println("-----------------------------------------------------------------");

        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void testUnrolledReduction(int size) {
        Random rng = new Random(900L + size);
        float[] a = new float[size];
        for (int i = 0; i < size; i++) {
            a[i] = (rng.nextFloat() - 0.5f) * 100.0f;
        }

        double ref = ScalarBenchmark.sumDouble(a);
        float w3Float = OptimizedVectorPricingEngine.sumUnrolled(a);
        double w3Double = OptimizedVectorPricingEngine.sumDoubleUnrolled(a);

        double tolF = Math.max(1e-4, Math.abs(ref) * 1e-4 + size * 1e-5);
        double tolD = Math.max(1e-4, Math.abs(ref) * 1e-5 + size * 1e-6);

        assertCondition("sumUnrolled size=" + size + " (mod32=" + (size % 32) + ")",
                Math.abs((double) w3Float - ref) <= tolF,
                "got=" + w3Float + ", ref=" + ref);
        assertCondition("sumDoubleUnrolled size=" + size + " (mod32=" + (size % 32) + ")",
                Math.abs(w3Double - ref) <= tolD,
                "got=" + w3Double + ", ref=" + ref);
    }

    private static void testPricingKernels(int size) {
        float[] z = VectorPricingEngine.generateStandardNormals(size, 42L + size);
        double sf = VectorPricingEngine.priceScalar(100f, 100f, 0.05f, 0.20f, 1.0f, z);
        double sd = VectorPricingEngine.priceScalarDouble(100, 100, 0.05, 0.20, 1.0, z);
        double w2 = VectorPricingEngine.priceVector(100f, 100f, 0.05f, 0.20f, 1.0f, z);
        double w3 = OptimizedVectorPricingEngine.priceVectorUnrolled(100f, 100f, 0.05f, 0.20f, 1.0f, z);
        double sa = OptimizedVectorPricingEngine.priceScalarAntithetic(100f, 100f, 0.05f, 0.20f, 1.0f, z);
        double va = OptimizedVectorPricingEngine.priceVectorAntithetic(100f, 100f, 0.05f, 0.20f, 1.0f, z);

        double relW3 = Math.abs(w3 - sf) / Math.max(1.0, Math.abs(sf));
        double relW3D = Math.abs(w3 - sd) / Math.max(1.0, Math.abs(sd));
        double relAnti = Math.abs(va - sa) / Math.max(1.0, Math.abs(sa));
        double diffW3W2 = Math.abs(w3 - w2);

        assertCondition(
                String.format(Locale.US, "pricing size=%7d | |w3-sf|=%.2e | |w3-w2|=%.2e | |va-sa|=%.2e",
                        size, Math.abs(w3 - sf), diffW3W2, Math.abs(va - sa)),
                relW3 <= 1e-5 && relW3D <= 1e-4 && relAnti <= 1e-5,
                "relW3=" + relW3 + ", relW3D=" + relW3D + ", relAnti=" + relAnti);
    }

    private static void testInvalidInputs() {
        OptimizedVectorPricingEngine eng = new OptimizedVectorPricingEngine();
        float[] empty = new float[0];
        float[] one = { 0.5f };

        assertThrowsIllegalArg("sumUnrolled(null)", () -> OptimizedVectorPricingEngine.sumUnrolled(null));
        assertThrowsIllegalArg("sumDoubleUnrolled(null)", () -> OptimizedVectorPricingEngine.sumDoubleUnrolled(null));
        assertThrowsIllegalArg("chunkSize=0", () -> new OptimizedVectorPricingEngine(42L, 0));
        assertThrowsIllegalArg("calculateCallPrice(null, 100)", () -> eng.calculateCallPrice(null, 100));
        assertThrowsIllegalArg("calculateCallPrice(atm, 0)", () -> eng.calculateCallPrice(new OptionParameters(100, 100, 0.05, 0.2, 1), 0));
        assertThrowsIllegalArg("priceVectorUnrolled(null z)", () -> OptimizedVectorPricingEngine.priceVectorUnrolled(100f, 100f, 0.05f, 0.2f, 1f, null));
        assertThrowsIllegalArg("priceVectorUnrolled(empty z)", () -> OptimizedVectorPricingEngine.priceVectorUnrolled(100f, 100f, 0.05f, 0.2f, 1f, empty));
        assertThrowsIllegalArg("priceVectorUnrolled(NaN spot)", () -> OptimizedVectorPricingEngine.priceVectorUnrolled(Float.NaN, 100f, 0.05f, 0.2f, 1f, one));
        assertThrowsIllegalArg("priceVectorUnrolled(+Inf strike)", () -> OptimizedVectorPricingEngine.priceVectorUnrolled(100f, Float.POSITIVE_INFINITY, 0.05f, 0.2f, 1f, one));
        assertThrowsIllegalArg("priceVectorAntithetic(NaN rate)", () -> OptimizedVectorPricingEngine.priceVectorAntithetic(100f, 100f, Float.NaN, 0.2f, 1f, one));
        assertThrowsIllegalArg("priceVectorAntithetic(NaN vol)", () -> OptimizedVectorPricingEngine.priceVectorAntithetic(100f, 100f, 0.05f, Float.NaN, 1f, one));
        assertThrowsIllegalArg("priceVectorAntithetic(-Inf time)", () -> OptimizedVectorPricingEngine.priceVectorAntithetic(100f, 100f, 0.05f, 0.2f, Float.NEGATIVE_INFINITY, one));
        assertThrowsIllegalArg("priceScalarAntithetic(empty z)", () -> OptimizedVectorPricingEngine.priceScalarAntithetic(100f, 100f, 0.05f, 0.2f, 1f, empty));
        assertThrowsIllegalArg("generateStandardNormals(-1)", () -> VectorPricingEngine.generateStandardNormals(-1, 42L));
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
}
