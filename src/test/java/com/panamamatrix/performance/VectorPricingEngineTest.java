package com.panamamatrix.performance;

import com.panamamatrix.finance.BlackScholes;
import com.panamamatrix.finance.OptionParameters;
import com.panamamatrix.finance.PricingCalculator;

import java.util.Locale;

/**
 * Standalone accuracy, edge-case, and statistical validation tests for VectorPricingEngine.
 * Compares vector float, scalar float, and scalar double on identical pre-generated z[]
 * inputs, and compares chunked Monte Carlo output against Black-Scholes using
 * standard error confidence intervals (not a fixed hard-coded error threshold).
 */
public class VectorPricingEngineTest {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {

        System.out.println("============================================================");
        System.out.println("   PANAMAMATRIX VECTOR PRICING ENGINE ACCURACY TESTS");
        System.out.println("============================================================");
        System.out.println();

        // 1. Tail handling & arbitrary sample counts on identical pre-generated z[]
        System.out.println("--- 1. TAIL HANDLING & IDENTICAL-INPUT ACCURACY ---");
        int[] sizes = { 1, 7, 8, 9, 15, 100, 1_003, 100_007, 1_000_003 };
        for (int size : sizes) {
            testBatchAccuracy(size, 100f, 100f, 0.05f, 0.20f, 1.0f);
        }

        // 2. Diverse financial scenarios on identical z[] (50,000 draws)
        System.out.println();
        System.out.println("--- 2. FINANCIAL SCENARIO ACCURACY (50,000 IDENTICAL DRAWS) ---");
        float[] z50k = VectorPricingEngine.generateStandardNormals(50_000, 42L);
        testScenario("At-the-money",     100f, 100f, 0.05f, 0.20f, 1.0f, z50k);
        testScenario("In-the-money",     130f, 100f, 0.05f, 0.20f, 1.0f, z50k);
        testScenario("Out-of-the-money",  70f, 100f, 0.05f, 0.20f, 1.0f, z50k);
        testScenario("High volatility",  100f, 100f, 0.05f, 0.60f, 1.0f, z50k);
        testScenario("Short maturity",   100f, 100f, 0.05f, 0.20f, 0.25f, z50k);
        testScenario("Long maturity",    100f, 100f, 0.05f, 0.20f, 2.0f, z50k);
        testScenario("Zero volatility",  110f, 100f, 0.05f, 0.0f,  1.0f, z50k);
        testScenario("Zero maturity",    110f, 100f, 0.05f, 0.20f, 0.0f, z50k);

        // 3. PricingCalculator interface + chunked execution + Black-Scholes CI check
        System.out.println();
        System.out.println("--- 3. BLACK-SCHOLES COMPARISON (STANDARD ERROR & CI) ---");
        testBlackScholesConfidence("ATM 1M sims",  new OptionParameters(100, 100, 0.05, 0.20, 1.0), 1_000_000);
        testBlackScholesConfidence("ITM 1M sims",  new OptionParameters(130, 100, 0.05, 0.20, 1.0), 1_000_000);
        testBlackScholesConfidence("OTM 1M sims",  new OptionParameters(70,  100, 0.05, 0.20, 1.0), 1_000_000);
        testBlackScholesConfidence("HighVol 500k", new OptionParameters(100, 100, 0.05, 0.60, 1.0), 500_000);

        // Test partial final chunk matches PricingCalculator contract
        PricingCalculator calc = new VectorPricingEngine(42L, 1_000);
        double chunkedPrice = calc.calculateCallPrice(new OptionParameters(100, 100, 0.05, 0.20, 1.0), 10_003);
        double singleBatchPrice = VectorPricingEngine.priceVector(
                100f, 100f, 0.05f, 0.20f, 1.0f,
                VectorPricingEngine.generateStandardNormals(10_003, 42L));
        double chunkDiff = Math.abs(chunkedPrice - singleBatchPrice);
        // Chunked buffer (1,000 floats) flushes float lane sums to double at chunk boundaries
        // instead of every 2,048 floats, so ~1e-7 IEEE-754 summation-order difference is expected.
        assertCondition(
                String.format(Locale.US,
                        "chunked calculateCallPrice (1000-float buffer, 10003 sims) | diff=%.2e (tol 1e-5)",
                        chunkDiff),
                chunkDiff <= 1e-5,
                "diff=" + chunkDiff);

        // 4. Input validation (null, empty, invalid values)
        System.out.println();
        System.out.println("--- 4. INPUT VALIDATION & EDGE CASES ---");
        testValidation();

        System.out.println();
        System.out.println("------------------------------------------------------------");
        System.out.println("TOTAL PASSED: " + passed + " | TOTAL FAILED: " + failed);
        System.out.println("------------------------------------------------------------");

        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void testBatchAccuracy(int size, float s, float k, float r, float sigma, float t) {
        float[] z = VectorPricingEngine.generateStandardNormals(size, 42L + size);
        double vecFloat = VectorPricingEngine.priceVector(s, k, r, sigma, t, z);
        double sclFloat = VectorPricingEngine.priceScalar(s, k, r, sigma, t, z);
        double sclDouble = VectorPricingEngine.priceScalarDouble(s, k, r, sigma, t, z);

        double absVecVsSclF = Math.abs(vecFloat - sclFloat);
        double relVecVsSclF = absVecVsSclF / Math.max(1.0, Math.abs(sclFloat));
        double absVecVsDbl = Math.abs(vecFloat - sclDouble);

        // Vector float (VectorOperators.EXP) vs Scalar float (Math.exp) should match tightly
        boolean okFloat = relVecVsSclF <= 1e-5;
        // Vector float vs double reference reflects ~32-bit float precision (looser than float-vs-float)
        boolean okDouble = absVecVsDbl / Math.max(1.0, Math.abs(sclDouble)) <= 1e-4;

        assertCondition(
                String.format(Locale.US,
                        "size=%7d (rem %d) | vec=%.6f | |v-sf|=%.2e | |v-sd|=%.2e",
                        size, size % 8, vecFloat, absVecVsSclF, absVecVsDbl),
                okFloat && okDouble,
                String.format(Locale.US, "relVecVsSclF=%.2e, absVecVsDbl=%.2e", relVecVsSclF, absVecVsDbl));
    }

    private static void testScenario(
            String label, float s, float k, float r, float sigma, float t, float[] z) {

        double vecFloat = VectorPricingEngine.priceVector(s, k, r, sigma, t, z);
        double sclFloat = VectorPricingEngine.priceScalar(s, k, r, sigma, t, z);
        double sclDouble = VectorPricingEngine.priceScalarDouble(s, k, r, sigma, t, z);

        double absVecVsSclF = Math.abs(vecFloat - sclFloat);
        double relVecVsSclF = absVecVsSclF / Math.max(1.0, Math.abs(sclFloat));
        double absVecVsDbl = Math.abs(vecFloat - sclDouble);
        double relVecVsDbl = absVecVsDbl / Math.max(1.0, Math.abs(sclDouble));

        assertCondition(
                String.format(Locale.US,
                        "%-17s | vec=%.5f | sf=%.5f | sd=%.5f | |v-sf|=%.2e | |v-sd|=%.2e",
                        label, vecFloat, sclFloat, sclDouble, absVecVsSclF, absVecVsDbl),
                relVecVsSclF <= 1e-5 && relVecVsDbl <= 1e-4,
                String.format(Locale.US, "relVF=%.2e relVD=%.2e", relVecVsSclF, relVecVsDbl));
    }

    private static void testBlackScholesConfidence(String label, OptionParameters option, int sims) {
        VectorPricingEngine engine = new VectorPricingEngine(42L, VectorPricingEngine.DEFAULT_CHUNK_SIZE);
        VectorPricingEngine.PricingStats stats = engine.calculateCallPriceWithStats(option, sims);
        double bsPrice = BlackScholes.calculateCallPrice(option);

        double diff = Math.abs(stats.price() - bsPrice);
        double zScore = stats.standardError() > 0.0 ? diff / stats.standardError() : 0.0;
        // 4-sigma confidence interval accounts for expected Monte Carlo sampling noise across scenarios
        double maxAllowed = Math.max(1e-5, 4.0 * stats.standardError());

        assertCondition(
                String.format(Locale.US,
                        "%-13s | MC=%.5f +/- %.5f (95%% CI) | BS=%.5f | diff=%.5f (%.2f SE)",
                        label, stats.price(), stats.ci95HalfWidth(), bsPrice, diff, zScore),
                diff <= maxAllowed,
                String.format(Locale.US, "diff=%.5f exceeded 4*SE=%.5f", diff, maxAllowed));
    }

    private static void testValidation() {
        VectorPricingEngine engine = new VectorPricingEngine();
        OptionParameters validOpt = new OptionParameters(100, 100, 0.05, 0.20, 1.0);
        float[] empty = new float[0];
        float[] one = { 0.5f };

        assertThrowsIllegalArg("new VectorPricingEngine(seed, 0)", () -> new VectorPricingEngine(42L, 0));
        assertThrowsIllegalArg("calculateCallPrice(null, 100)", () -> engine.calculateCallPrice(null, 100));
        assertThrowsIllegalArg("calculateCallPrice(opt, 0)", () -> engine.calculateCallPrice(validOpt, 0));
        assertThrowsIllegalArg("calculateCallPrice(opt, -10)", () -> engine.calculateCallPrice(validOpt, -10));
        assertThrowsIllegalArg("priceVector(null z)", () -> VectorPricingEngine.priceVector(100f, 100f, 0.05f, 0.2f, 1f, null));
        assertThrowsIllegalArg("priceVector(empty z)", () -> VectorPricingEngine.priceVector(100f, 100f, 0.05f, 0.2f, 1f, empty));
        assertThrowsIllegalArg("priceScalar(null z)", () -> VectorPricingEngine.priceScalar(100f, 100f, 0.05f, 0.2f, 1f, null));
        assertThrowsIllegalArg("priceScalar(empty z)", () -> VectorPricingEngine.priceScalar(100f, 100f, 0.05f, 0.2f, 1f, empty));
        assertThrowsIllegalArg("priceScalarDouble(null z)", () -> VectorPricingEngine.priceScalarDouble(100, 100, 0.05, 0.2, 1, null));
        assertThrowsIllegalArg("priceScalarDouble(empty z)", () -> VectorPricingEngine.priceScalarDouble(100, 100, 0.05, 0.2, 1, empty));
        assertThrowsIllegalArg("priceVector(negative spot)", () -> VectorPricingEngine.priceVector(-1f, 100f, 0.05f, 0.2f, 1f, one));
        assertThrowsIllegalArg("priceVector(negative vol)", () -> VectorPricingEngine.priceVector(100f, 100f, 0.05f, -0.1f, 1f, one));
        assertThrowsIllegalArg("priceVector(negative time)", () -> VectorPricingEngine.priceVector(100f, 100f, 0.05f, 0.2f, -1f, one));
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
