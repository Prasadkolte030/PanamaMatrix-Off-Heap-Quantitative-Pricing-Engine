package com.panamamatrix.performance;

import com.panamamatrix.finance.BlackScholes;
import com.panamamatrix.finance.OptionParameters;
import com.panamamatrix.finance.PricingCalculator;
import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.VectorOperators;
import jdk.incubator.vector.VectorSpecies;

import java.util.Locale;
import java.util.Random;

/**
 * SIMD-accelerated European Call option pricing engine using Monte Carlo
 * simulation and the Java Vector API (FloatVector.SPECIES_256).
 *
 * <p>Implements {@link PricingCalculator} so it can plug directly into the
 * PanamaMatrix finance module without modifying other team members' files.</p>
 *
 * <p>Key design choices:
 * <ul>
 *   <li>Uses chunked random buffers ({@value #DEFAULT_CHUNK_SIZE} floats = 64 KB)
 *       so very large simulation counts never allocate one huge heap array.</li>
 *   <li>Accumulates payoff totals in {@code double} to reduce floating-point
 *       summation drift over large simulation counts.</li>
 *   <li>Handles arbitrary array/chunk lengths via {@code SPECIES.loopBound()}
 *       followed by a scalar tail loop.</li>
 * </ul>
 */
public class VectorPricingEngine implements PricingCalculator {

    private static final VectorSpecies<Float> SPECIES = FloatVector.SPECIES_256;

    /** 16,384 floats = 64 KB reusable buffer (multiple of 8, fits in CPU cache). */
    public static final int DEFAULT_CHUNK_SIZE = 16_384;

    /** Flush SIMD float lane sums into a double accumulator every 2,048 elements. */
    private static final int FLUSH_STRIDE = SPECIES.length() * 256;

    private static final long DEFAULT_SEED = 42L;

    private final long seed;
    private final int chunkSize;

    /** Result container holding an option price estimate and its Monte Carlo standard error. */
    public record PricingStats(double price, double standardError, int simulations) {
        public double ci95HalfWidth() {
            return 1.96 * standardError;
        }

        public double ci997HalfWidth() {
            return 3.0 * standardError;
        }
    }

    public VectorPricingEngine() {
        this(DEFAULT_SEED, DEFAULT_CHUNK_SIZE);
    }

    public VectorPricingEngine(long seed, int chunkSize) {
        if (chunkSize <= 0) {
            throw new IllegalArgumentException("Chunk size must be greater than zero.");
        }
        this.seed = seed;
        this.chunkSize = chunkSize;
    }

    /**
     * Generates a reusable array of standard normal draws N(0, 1).
     * Intended for fair benchmarking and accuracy comparisons where scalar and
     * vector paths must evaluate identical inputs.
     */
    public static float[] generateStandardNormals(int count, long seed) {
        if (count < 0) {
            throw new IllegalArgumentException("Sample count must not be negative.");
        }
        Random random = new Random(seed);
        float[] z = new float[count];
        for (int i = 0; i < count; i++) {
            z[i] = (float) random.nextGaussian();
        }
        return z;
    }

    /**
     * Implements {@link PricingCalculator#calculateCallPrice(OptionParameters, int)}
     * using chunked {@code FloatVector.SPECIES_256} execution and {@code double}
     * payoff accumulation.
     */
    @Override
    public double calculateCallPrice(OptionParameters option, int simulations) {
        validateOptionAndSimulations(option, simulations);

        double S = option.getStockPrice();
        double K = option.getStrikePrice();
        double r = option.getRiskFreeRate();
        double sigma = option.getVolatility();
        double T = option.getTimeToMaturity();

        if (T == 0.0) {
            return Math.max(S - K, 0.0);
        }
        if (sigma == 0.0) {
            double futureSpot = S * Math.exp(r * T);
            return Math.exp(-r * T) * Math.max(futureSpot - K, 0.0);
        }

        float fS = (float) S;
        float fK = (float) K;
        float drift = (float) ((r - 0.5 * sigma * sigma) * T);
        float diffusion = (float) (sigma * Math.sqrt(T));
        double discount = Math.exp(-r * T);

        int bufferLength = Math.min(chunkSize, simulations);
        float[] zBuffer = new float[bufferLength];
        Random random = new Random(seed);

        double totalPayoff = 0.0;
        int remaining = simulations;

        while (remaining > 0) {
            int currentChunk = Math.min(bufferLength, remaining);
            for (int i = 0; i < currentChunk; i++) {
                zBuffer[i] = (float) random.nextGaussian();
            }
            totalPayoff += sumPayoffsVector(fS, fK, drift, diffusion, zBuffer, currentChunk);
            remaining -= currentChunk;
        }

        return discount * (totalPayoff / simulations);
    }

    /**
     * Computes both the vectorized Monte Carlo call price and its sample standard error
     * using the same chunked execution pattern (no giant array allocation).
     */
    public PricingStats calculateCallPriceWithStats(OptionParameters option, int simulations) {
        validateOptionAndSimulations(option, simulations);

        double S = option.getStockPrice();
        double K = option.getStrikePrice();
        double r = option.getRiskFreeRate();
        double sigma = option.getVolatility();
        double T = option.getTimeToMaturity();

        if (T == 0.0) {
            return new PricingStats(Math.max(S - K, 0.0), 0.0, simulations);
        }
        if (sigma == 0.0) {
            double price = Math.exp(-r * T) * Math.max(S * Math.exp(r * T) - K, 0.0);
            return new PricingStats(price, 0.0, simulations);
        }

        float fS = (float) S;
        float fK = (float) K;
        float drift = (float) ((r - 0.5 * sigma * sigma) * T);
        float diffusion = (float) (sigma * Math.sqrt(T));
        double discount = Math.exp(-r * T);

        int bufferLength = Math.min(chunkSize, simulations);
        float[] zBuffer = new float[bufferLength];
        float[] payoffBuffer = new float[bufferLength];
        Random random = new Random(seed);

        double sum = 0.0;
        double sumSq = 0.0;
        int remaining = simulations;

        while (remaining > 0) {
            int currentChunk = Math.min(bufferLength, remaining);
            for (int i = 0; i < currentChunk; i++) {
                zBuffer[i] = (float) random.nextGaussian();
            }
            computePayoffsVector(fS, fK, drift, diffusion, zBuffer, payoffBuffer, currentChunk);
            for (int i = 0; i < currentChunk; i++) {
                double discountedPayoff = discount * payoffBuffer[i];
                sum += discountedPayoff;
                sumSq += discountedPayoff * discountedPayoff;
            }
            remaining -= currentChunk;
        }

        double mean = sum / simulations;
        double variance = 0.0;
        if (simulations > 1) {
            double numerator = sumSq - (sum * sum) / simulations;
            variance = Math.max(0.0, numerator / (simulations - 1));
        }
        double standardError = Math.sqrt(variance / simulations);

        return new PricingStats(mean, standardError, simulations);
    }

    /**
     * Prices a European call option on a pre-generated {@code float[] z} batch using
     * {@code FloatVector.SPECIES_256} (8 simulations per vector instruction) with
     * {@code double} payoff accumulation and a scalar tail loop.
     */
    public static double priceVector(
            float stockPrice,
            float strikePrice,
            float riskFreeRate,
            float volatility,
            float timeToMaturity,
            float[] z) {

        validateBatchInputs(stockPrice, strikePrice, volatility, timeToMaturity, z);

        if (timeToMaturity == 0.0f) {
            return Math.max(stockPrice - strikePrice, 0.0);
        }
        if (volatility == 0.0f) {
            double futureSpot = stockPrice * Math.exp((double) riskFreeRate * timeToMaturity);
            return Math.exp(-(double) riskFreeRate * timeToMaturity)
                    * Math.max(futureSpot - strikePrice, 0.0);
        }

        float drift = (float) (((double) riskFreeRate - 0.5 * volatility * volatility) * timeToMaturity);
        float diffusion = (float) (volatility * Math.sqrt(timeToMaturity));
        double discount = Math.exp(-(double) riskFreeRate * timeToMaturity);

        double totalPayoff = sumPayoffsVector(stockPrice, strikePrice, drift, diffusion, z, z.length);
        return discount * (totalPayoff / z.length);
    }

    /**
     * Scalar {@code float} baseline on the exact same pre-generated {@code float[] z}
     * batch, using {@code double} accumulation to keep the comparison fair.
     */
    public static double priceScalar(
            float stockPrice,
            float strikePrice,
            float riskFreeRate,
            float volatility,
            float timeToMaturity,
            float[] z) {

        validateBatchInputs(stockPrice, strikePrice, volatility, timeToMaturity, z);

        if (timeToMaturity == 0.0f) {
            return Math.max(stockPrice - strikePrice, 0.0);
        }
        if (volatility == 0.0f) {
            double futureSpot = stockPrice * Math.exp((double) riskFreeRate * timeToMaturity);
            return Math.exp(-(double) riskFreeRate * timeToMaturity)
                    * Math.max(futureSpot - strikePrice, 0.0);
        }

        float drift = (float) (((double) riskFreeRate - 0.5 * volatility * volatility) * timeToMaturity);
        float diffusion = (float) (volatility * Math.sqrt(timeToMaturity));
        double discount = Math.exp(-(double) riskFreeRate * timeToMaturity);

        double totalPayoff = 0.0;
        for (int i = 0; i < z.length; i++) {
            float exponent = Math.fma(z[i], diffusion, drift);
            float finalPrice = stockPrice * (float) Math.exp(exponent);
            float payoff = Math.max(finalPrice - strikePrice, 0.0f);
            totalPayoff += payoff;
        }

        return discount * (totalPayoff / z.length);
    }

    /**
     * High-precision scalar {@code double} reference on the exact same {@code z} values
     * (widening each {@code float} draw to {@code double}) to isolate {@code float}-vs-{@code double}
     * rounding error independently of random sampling noise.
     */
    public static double priceScalarDouble(
            double stockPrice,
            double strikePrice,
            double riskFreeRate,
            double volatility,
            double timeToMaturity,
            float[] z) {

        validateBatchInputs(stockPrice, strikePrice, volatility, timeToMaturity, z);

        if (timeToMaturity == 0.0) {
            return Math.max(stockPrice - strikePrice, 0.0);
        }
        if (volatility == 0.0) {
            double futureSpot = stockPrice * Math.exp(riskFreeRate * timeToMaturity);
            return Math.exp(-riskFreeRate * timeToMaturity)
                    * Math.max(futureSpot - strikePrice, 0.0);
        }

        double drift = (riskFreeRate - 0.5 * volatility * volatility) * timeToMaturity;
        double diffusion = volatility * Math.sqrt(timeToMaturity);
        double discount = Math.exp(-riskFreeRate * timeToMaturity);

        double totalPayoff = 0.0;
        for (int i = 0; i < z.length; i++) {
            double finalPrice = stockPrice * Math.exp(drift + diffusion * (double) z[i]);
            double payoff = Math.max(finalPrice - strikePrice, 0.0);
            totalPayoff += payoff;
        }

        return discount * (totalPayoff / z.length);
    }

    private static double sumPayoffsVector(
            float stockPrice,
            float strikePrice,
            float drift,
            float diffusion,
            float[] z,
            int count) {

        int i = 0;
        int upperBound = SPECIES.loopBound(count);

        FloatVector vSpot = FloatVector.broadcast(SPECIES, stockPrice);
        FloatVector vStrike = FloatVector.broadcast(SPECIES, strikePrice);
        FloatVector vDrift = FloatVector.broadcast(SPECIES, drift);
        FloatVector vDiffusion = FloatVector.broadcast(SPECIES, diffusion);
        FloatVector vZero = FloatVector.zero(SPECIES);

        double totalPayoff = 0.0;

        while (i < upperBound) {
            int chunkEnd = Math.min(i + FLUSH_STRIDE, upperBound);
            FloatVector vSum = FloatVector.zero(SPECIES);

            for (; i < chunkEnd; i += SPECIES.length()) {
                FloatVector vz = FloatVector.fromArray(SPECIES, z, i);
                FloatVector exponent = vz.fma(vDiffusion, vDrift);
                FloatVector finalPrice = vSpot.mul(exponent.lanewise(VectorOperators.EXP));
                FloatVector payoff = finalPrice.sub(vStrike).max(vZero);
                vSum = vSum.add(payoff);
            }

            // Flush float lane sums into double to prevent large-N accumulation drift
            totalPayoff += vSum.reduceLanes(VectorOperators.ADD);
        }

        // Scalar tail loop for remaining 0..7 elements
        for (; i < count; i++) {
            float exponent = Math.fma(z[i], diffusion, drift);
            float finalPrice = stockPrice * (float) Math.exp(exponent);
            totalPayoff += Math.max(finalPrice - strikePrice, 0.0f);
        }

        return totalPayoff;
    }

    private static void computePayoffsVector(
            float stockPrice,
            float strikePrice,
            float drift,
            float diffusion,
            float[] z,
            float[] payoffs,
            int count) {

        int i = 0;
        int upperBound = SPECIES.loopBound(count);

        FloatVector vSpot = FloatVector.broadcast(SPECIES, stockPrice);
        FloatVector vStrike = FloatVector.broadcast(SPECIES, strikePrice);
        FloatVector vDrift = FloatVector.broadcast(SPECIES, drift);
        FloatVector vDiffusion = FloatVector.broadcast(SPECIES, diffusion);
        FloatVector vZero = FloatVector.zero(SPECIES);

        for (; i < upperBound; i += SPECIES.length()) {
            FloatVector vz = FloatVector.fromArray(SPECIES, z, i);
            FloatVector exponent = vz.fma(vDiffusion, vDrift);
            FloatVector finalPrice = vSpot.mul(exponent.lanewise(VectorOperators.EXP));
            finalPrice.sub(vStrike).max(vZero).intoArray(payoffs, i);
        }

        for (; i < count; i++) {
            float exponent = Math.fma(z[i], diffusion, drift);
            float finalPrice = stockPrice * (float) Math.exp(exponent);
            payoffs[i] = Math.max(finalPrice - strikePrice, 0.0f);
        }
    }

    private static void validateOptionAndSimulations(OptionParameters option, int simulations) {
        if (option == null) {
            throw new IllegalArgumentException("Option parameters must not be null.");
        }
        if (simulations <= 0) {
            throw new IllegalArgumentException("Simulations must be greater than zero.");
        }
    }

    private static void validateBatchInputs(
            double stockPrice,
            double strikePrice,
            double volatility,
            double timeToMaturity,
            float[] z) {

        if (stockPrice <= 0.0 || strikePrice <= 0.0) {
            throw new IllegalArgumentException("Stock price and strike price must be positive.");
        }
        if (volatility < 0.0) {
            throw new IllegalArgumentException("Volatility must not be negative.");
        }
        if (timeToMaturity < 0.0) {
            throw new IllegalArgumentException("Time to maturity must not be negative.");
        }
        if (z == null || z.length == 0) {
            throw new IllegalArgumentException("Random draw array z must not be null or empty.");
        }
    }

    public static void main(String[] args) {
        OptionParameters option = new OptionParameters(100.0, 100.0, 0.05, 0.20, 1.0);
        int simulations = 1_000_000;

        VectorPricingEngine engine = new VectorPricingEngine();
        PricingStats stats = engine.calculateCallPriceWithStats(option, simulations);
        double bsPrice = BlackScholes.calculateCallPrice(option);

        System.out.println("============================================================");
        System.out.println("   PANAMAMATRIX VECTOR PRICING ENGINE (SPECIES_256)");
        System.out.println("============================================================");
        System.out.printf(Locale.US, "Simulations          : %,d (chunk size: %,d floats)%n",
                simulations, DEFAULT_CHUNK_SIZE);
        System.out.printf(Locale.US, "Vector MC Price      : %.6f%n", stats.price());
        System.out.printf(Locale.US, "MC Std Error (SE)    : %.6f (95%% CI: +/- %.6f)%n",
                stats.standardError(), stats.ci95HalfWidth());
        System.out.printf(Locale.US, "Black-Scholes Price  : %.6f%n", bsPrice);
        System.out.printf(Locale.US, "|Vector MC - BS|     : %.6f (%.2f SE)%n",
                Math.abs(stats.price() - bsPrice),
                Math.abs(stats.price() - bsPrice) / stats.standardError());
    }
}

