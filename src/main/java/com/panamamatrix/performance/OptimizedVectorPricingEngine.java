package com.panamamatrix.performance;

import com.panamamatrix.finance.BlackScholes;
import com.panamamatrix.finance.MonteCarlo;
import com.panamamatrix.finance.OptionParameters;
import com.panamamatrix.finance.PricingCalculator;
import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.VectorOperators;
import jdk.incubator.vector.VectorSpecies;

import java.util.Locale;
import java.util.Random;

/**
 * Week 3 optimized SIMD European Call option pricing engine using
 * {@code FloatVector.SPECIES_256} (8 floats per vector).
 *
 * <p>Keeps Week 2's {@link VectorPricingEngine} completely untouched and adds
 * measurable optimizations inside {@code com.panamamatrix.performance}:
 * <ul>
 *   <li><b>4-way unrolled reductions</b> ({@link #sumUnrolled}, {@link #sumDoubleUnrolled})
 *       using independent vector accumulators to reduce loop-carried latency.</li>
 *   <li><b>2-way unrolled pricing loop</b> ({@link #priceVectorUnrolled}) using
 *       two independent vector accumulators for instruction-level parallelism.</li>
 *   <li><b>Antithetic variates</b> ({@link #priceVectorAntithetic} and default
 *       {@link #calculateCallPrice}): each loaded {@code z} draw evaluates both
 *       {@code +z} and {@code -z}, cutting RNG calls and memory reads in half
 *       while reducing Monte Carlo variance for European call options.</li>
 *   <li><b>Two-pass, single-buffer stats</b> ({@link #calculateCallPriceWithStats}):
 *       eliminates Week 2's temporary {@code payoffBuffer} allocation and uses
 *       Chan's parallel variance formula in {@code double} to avoid catastrophic
 *       cancellation on extreme high-mean / low-variance options.</li>
 *   <li><b>Strict finite-input validation</b>: rejects {@code NaN} and
 *       {@code Infinity} in option pricing parameters (and {@code null} arrays).</li>
 * </ul>
 *
 * <p><b>Off-heap note:</b> {@code OffHeapMemoryManager} currently keeps its
 * {@code MemorySegment} field {@code private} with no accessor, so direct
 * zero-copy off-heap SIMD access is not yet possible without modifying another
 * team member's file. This class uses cache-friendly reusable {@code float[]}
 * buffers instead.</p>
 */
public class OptimizedVectorPricingEngine implements PricingCalculator {

    private static final VectorSpecies<Float> SPECIES = FloatVector.SPECIES_256;
    private static final int LANES = SPECIES.length(); // 8 floats for SPECIES_256
    private static final int UNROLL_2 = LANES * 2;     // 16 floats
    private static final int UNROLL_4 = LANES * 4;     // 32 floats

    /** 16,384 floats = 64 KB reusable buffer (multiple of 32, fits in CPU cache). */
    public static final int DEFAULT_CHUNK_SIZE = 16_384;

    /** Flush SIMD float lane sums into double every 2,048 floats to avoid drift. */
    private static final int FLUSH_STRIDE = LANES * 256;

    private static final long DEFAULT_SEED = 42L;

    private final long seed;
    private final int chunkSize;

    /** Result container holding an option price estimate and its standard error. */
    public record PricingStats(
            double price,
            double standardError,
            int simulations,
            boolean antithetic) {

        public double ci95HalfWidth() {
            return 1.96 * standardError;
        }

        public double ci997HalfWidth() {
            return 3.0 * standardError;
        }
    }

    /** Internal accumulator for Chan's numerically stable parallel variance merge. */
    private static final class OnlineVariance {
        private long count = 0L;
        private double mean = 0.0;
        private double m2 = 0.0;

        void merge(long batchCount, double batchMean, double batchM2) {
            if (batchCount == 0L) {
                return;
            }
            if (count == 0L) {
                count = batchCount;
                mean = batchMean;
                m2 = batchM2;
                return;
            }
            double delta = batchMean - mean;
            long newCount = count + batchCount;
            mean += delta * ((double) batchCount / newCount);
            m2 += batchM2 + delta * delta * ((double) count * batchCount / newCount);
            count = newCount;
        }

        void add(double value) {
            count++;
            double delta = value - mean;
            mean += delta / count;
            double delta2 = value - mean;
            m2 += delta * delta2;
        }

        double sampleVariance() {
            return count > 1L ? Math.max(0.0, m2 / (count - 1L)) : 0.0;
        }

        double standardError() {
            return count > 1L ? Math.sqrt(sampleVariance() / count) : 0.0;
        }
    }

    public OptimizedVectorPricingEngine() {
        this(DEFAULT_SEED, DEFAULT_CHUNK_SIZE);
    }

    public OptimizedVectorPricingEngine(long seed, int chunkSize) {
        if (chunkSize <= 0) {
            throw new IllegalArgumentException("Chunk size must be greater than zero.");
        }
        this.seed = seed;
        this.chunkSize = chunkSize;
    }

    /**
     * 4-way unrolled {@code FloatVector.SPECIES_256} sum returning {@code float}.
     * Breaks the single-accumulator dependency chain with 4 independent vector sums.
     */
    public static float sumUnrolled(float[] a) {
        validateFiniteArray(a, "Input array a");

        int n = a.length;
        int i = 0;
        int unrollBound = n - (n % UNROLL_4);
        int vecBound = SPECIES.loopBound(n);

        FloatVector s0 = FloatVector.zero(SPECIES);
        FloatVector s1 = FloatVector.zero(SPECIES);
        FloatVector s2 = FloatVector.zero(SPECIES);
        FloatVector s3 = FloatVector.zero(SPECIES);

        for (; i < unrollBound; i += UNROLL_4) {
            s0 = s0.add(FloatVector.fromArray(SPECIES, a, i));
            s1 = s1.add(FloatVector.fromArray(SPECIES, a, i + LANES));
            s2 = s2.add(FloatVector.fromArray(SPECIES, a, i + 2 * LANES));
            s3 = s3.add(FloatVector.fromArray(SPECIES, a, i + 3 * LANES));
        }

        for (; i < vecBound; i += LANES) {
            s0 = s0.add(FloatVector.fromArray(SPECIES, a, i));
        }

        FloatVector combined = s0.add(s1).add(s2.add(s3));
        float total = combined.reduceLanes(VectorOperators.ADD);

        for (; i < n; i++) {
            total += a[i];
        }
        return total;
    }

    /**
     * 4-way unrolled {@code FloatVector.SPECIES_256} sum flushing vector lane sums
     * into a {@code double} accumulator every {@value #FLUSH_STRIDE} elements to
     * preserve high accuracy across large arrays.
     */
    public static double sumDoubleUnrolled(float[] a) {
        validateFiniteArray(a, "Input array a");

        int n = a.length;
        int i = 0;
        int vecBound = SPECIES.loopBound(n);
        double total = 0.0;

        while (i < vecBound) {
            int chunkEnd = Math.min(i + FLUSH_STRIDE, vecBound);
            int unrollEnd = i + ((chunkEnd - i) / UNROLL_4) * UNROLL_4;

            FloatVector s0 = FloatVector.zero(SPECIES);
            FloatVector s1 = FloatVector.zero(SPECIES);
            FloatVector s2 = FloatVector.zero(SPECIES);
            FloatVector s3 = FloatVector.zero(SPECIES);

            for (; i < unrollEnd; i += UNROLL_4) {
                s0 = s0.add(FloatVector.fromArray(SPECIES, a, i));
                s1 = s1.add(FloatVector.fromArray(SPECIES, a, i + LANES));
                s2 = s2.add(FloatVector.fromArray(SPECIES, a, i + 2 * LANES));
                s3 = s3.add(FloatVector.fromArray(SPECIES, a, i + 3 * LANES));
            }

            for (; i < chunkEnd; i += LANES) {
                s0 = s0.add(FloatVector.fromArray(SPECIES, a, i));
            }

            total += s0.add(s1).add(s2.add(s3)).reduceLanes(VectorOperators.ADD);
        }

        for (; i < n; i++) {
            total += a[i];
        }
        return total;
    }

    /**
     * Implements {@link PricingCalculator#calculateCallPrice(OptionParameters, int)}
     * using chunked antithetic SIMD execution (half the RNG draws and memory loads
     * of standard Monte Carlo) with {@code double} payoff accumulation.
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
            return Math.exp(-r * T) * Math.max(S * Math.exp(r * T) - K, 0.0);
        }

        float fS = (float) S;
        float fK = (float) K;
        float drift = (float) ((r - 0.5 * sigma * sigma) * T);
        float diffusion = (float) (sigma * Math.sqrt(T));
        double discount = Math.exp(-r * T);

        int pairs = simulations / 2;
        boolean hasOddSample = (simulations % 2) != 0;

        int bufferLength = Math.max(1, Math.min(chunkSize, Math.max(pairs, 1)));
        float[] zBuffer = new float[bufferLength];
        Random random = new Random(seed);

        double totalPayoff = 0.0;
        int remainingPairs = pairs;

        while (remainingPairs > 0) {
            int currentChunk = Math.min(bufferLength, remainingPairs);
            for (int i = 0; i < currentChunk; i++) {
                zBuffer[i] = (float) random.nextGaussian();
            }
            // Each z generates both +z and -z, so sum of both payoffs contributes 2 samples
            totalPayoff += 2.0 * sumAntitheticPayoffsVector(
                    fS, fK, drift, diffusion, zBuffer, currentChunk);
            remainingPairs -= currentChunk;
        }

        if (hasOddSample) {
            float zLast = (float) random.nextGaussian();
            float finalPrice = fS * (float) Math.exp(Math.fma(zLast, diffusion, drift));
            totalPayoff += Math.max(finalPrice - fK, 0.0f);
        }

        return discount * (totalPayoff / simulations);
    }

    /**
     * Standard (non-antithetic) chunked SIMD pricing using the 2-way unrolled kernel,
     * for fair end-to-end comparison against Week 2's {@link VectorPricingEngine}.
     */
    public double calculateCallPriceStandard(OptionParameters option, int simulations) {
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
            return Math.exp(-r * T) * Math.max(S * Math.exp(r * T) - K, 0.0);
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
            totalPayoff += sumPayoffsVectorUnrolled(fS, fK, drift, diffusion, zBuffer, currentChunk);
            remaining -= currentChunk;
        }

        return discount * (totalPayoff / simulations);
    }

    /**
     * Two-pass, single-buffer chunked antithetic SIMD pricing with numerically stable Chan's
     * parallel variance (no extra {@code payoffBuffer} allocation and immune to
     * one-pass {@code sumSq - sum^2/n} catastrophic cancellation).
     *
     * <p>The standard error is computed over the independent antithetic pair averages
     * {@code Y_i = 0.5 * (payoff(+z_i) + payoff(-z_i))}, which is the exact valid
     * estimator for antithetic sampling variance.</p>
     */
    public PricingStats calculateCallPriceWithStats(OptionParameters option, int simulations) {
        validateOptionAndSimulations(option, simulations);

        double S = option.getStockPrice();
        double K = option.getStrikePrice();
        double r = option.getRiskFreeRate();
        double sigma = option.getVolatility();
        double T = option.getTimeToMaturity();

        if (T == 0.0) {
            return new PricingStats(Math.max(S - K, 0.0), 0.0, simulations, true);
        }
        if (sigma == 0.0) {
            double price = Math.exp(-r * T) * Math.max(S * Math.exp(r * T) - K, 0.0);
            return new PricingStats(price, 0.0, simulations, true);
        }

        float fS = (float) S;
        float fK = (float) K;
        float drift = (float) ((r - 0.5 * sigma * sigma) * T);
        float diffusion = (float) (sigma * Math.sqrt(T));
        double discount = Math.exp(-r * T);

        int pairs = simulations / 2;
        boolean hasOddSample = (simulations % 2) != 0;

        int bufferLength = Math.max(1, Math.min(chunkSize, Math.max(pairs, 1)));
        float[] zBuffer = new float[bufferLength];
        Random random = new Random(seed);

        OnlineVariance pairStats = new OnlineVariance();
        double totalPayoff = 0.0;
        int remainingPairs = pairs;

        while (remainingPairs > 0) {
            int currentChunk = Math.min(bufferLength, remainingPairs);
            for (int i = 0; i < currentChunk; i++) {
                zBuffer[i] = (float) random.nextGaussian();
            }
            // Fused SIMD pass computes chunk mean and M2 of discounted antithetic pair averages
            double chunkSum = accumulateAntitheticChunkStats(
                    fS, fK, drift, diffusion, discount, zBuffer, currentChunk, pairStats);
            totalPayoff += 2.0 * chunkSum;
            remainingPairs -= currentChunk;
        }

        if (hasOddSample) {
            float zLast = (float) random.nextGaussian();
            float finalPrice = fS * (float) Math.exp(Math.fma(zLast, diffusion, drift));
            double oddPayoff = Math.max(finalPrice - fK, 0.0f);
            totalPayoff += oddPayoff;
            pairStats.add(discount * oddPayoff);
        }

        double price = discount * (totalPayoff / simulations);
        return new PricingStats(price, pairStats.standardError(), simulations, true);
    }

    /**
     * Two-pass, single-buffer non-antithetic chunked SIMD pricing with Chan's variance and
     * zero extra {@code payoffBuffer} allocation (for direct comparison with
     * Week 2's {@link VectorPricingEngine#calculateCallPriceWithStats}).
     */
    public PricingStats calculateCallPriceStandardWithStats(OptionParameters option, int simulations) {
        validateOptionAndSimulations(option, simulations);

        double S = option.getStockPrice();
        double K = option.getStrikePrice();
        double r = option.getRiskFreeRate();
        double sigma = option.getVolatility();
        double T = option.getTimeToMaturity();

        if (T == 0.0) {
            return new PricingStats(Math.max(S - K, 0.0), 0.0, simulations, false);
        }
        if (sigma == 0.0) {
            double price = Math.exp(-r * T) * Math.max(S * Math.exp(r * T) - K, 0.0);
            return new PricingStats(price, 0.0, simulations, false);
        }

        float fS = (float) S;
        float fK = (float) K;
        float drift = (float) ((r - 0.5 * sigma * sigma) * T);
        float diffusion = (float) (sigma * Math.sqrt(T));
        double discount = Math.exp(-r * T);

        int bufferLength = Math.min(chunkSize, simulations);
        float[] zBuffer = new float[bufferLength];
        Random random = new Random(seed);

        OnlineVariance stats = new OnlineVariance();
        int remaining = simulations;

        while (remaining > 0) {
            int currentChunk = Math.min(bufferLength, remaining);
            for (int i = 0; i < currentChunk; i++) {
                zBuffer[i] = (float) random.nextGaussian();
            }
            accumulateStandardChunkStats(
                    fS, fK, drift, diffusion, discount, zBuffer, currentChunk, stats);
            remaining -= currentChunk;
        }

        return new PricingStats(stats.mean, stats.standardError(), simulations, false);
    }

    /**
     * 2-way unrolled {@code FloatVector.SPECIES_256} kernel on a pre-generated
     * {@code float[] z} array (16 simulations per loop step + 8-lane &amp; scalar tails).
     */
    public static double priceVectorUnrolled(
            float stockPrice,
            float strikePrice,
            float riskFreeRate,
            float volatility,
            float timeToMaturity,
            float[] z) {

        validateBatchInputs(stockPrice, strikePrice, riskFreeRate, volatility, timeToMaturity, z);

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

        double totalPayoff = sumPayoffsVectorUnrolled(stockPrice, strikePrice, drift, diffusion, z, z.length);
        return discount * (totalPayoff / z.length);
    }

    /**
     * Antithetic {@code FloatVector.SPECIES_256} kernel evaluating both {@code +z[i]}
     * and {@code -z[i]} for each element in {@code z} (effectively {@code 2 * z.length}
     * simulations using half the memory traffic).
     */
    public static double priceVectorAntithetic(
            float stockPrice,
            float strikePrice,
            float riskFreeRate,
            float volatility,
            float timeToMaturity,
            float[] z) {

        validateBatchInputs(stockPrice, strikePrice, riskFreeRate, volatility, timeToMaturity, z);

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

        double avgPairSum = sumAntitheticPayoffsVector(stockPrice, strikePrice, drift, diffusion, z, z.length);
        return discount * (avgPairSum / z.length);
    }

    /**
     * Matching scalar antithetic {@code float} baseline on the exact same {@code z[]}.
     */
    public static double priceScalarAntithetic(
            float stockPrice,
            float strikePrice,
            float riskFreeRate,
            float volatility,
            float timeToMaturity,
            float[] z) {

        validateBatchInputs(stockPrice, strikePrice, riskFreeRate, volatility, timeToMaturity, z);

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

        double totalPairAvg = 0.0;
        for (int i = 0; i < z.length; i++) {
            float zi = z[i];
            float pPos = stockPrice * (float) Math.exp(Math.fma(zi, diffusion, drift));
            float pNeg = stockPrice * (float) Math.exp(Math.fma(-zi, diffusion, drift));
            float payoffAvg = 0.5f * (Math.max(pPos - strikePrice, 0.0f) + Math.max(pNeg - strikePrice, 0.0f));
            totalPairAvg += payoffAvg;
        }

        return discount * (totalPairAvg / z.length);
    }

    private static double sumPayoffsVectorUnrolled(
            float stockPrice,
            float strikePrice,
            float drift,
            float diffusion,
            float[] z,
            int count) {

        int i = 0;
        int vecBound = SPECIES.loopBound(count);

        FloatVector vSpot = FloatVector.broadcast(SPECIES, stockPrice);
        FloatVector vStrike = FloatVector.broadcast(SPECIES, strikePrice);
        FloatVector vDrift = FloatVector.broadcast(SPECIES, drift);
        FloatVector vDiffusion = FloatVector.broadcast(SPECIES, diffusion);
        FloatVector vZero = FloatVector.zero(SPECIES);

        double totalPayoff = 0.0;

        while (i < vecBound) {
            int chunkEnd = Math.min(i + FLUSH_STRIDE, vecBound);
            int unrollEnd = i + ((chunkEnd - i) / UNROLL_2) * UNROLL_2;

            FloatVector sum0 = FloatVector.zero(SPECIES);
            FloatVector sum1 = FloatVector.zero(SPECIES);

            for (; i < unrollEnd; i += UNROLL_2) {
                FloatVector z0 = FloatVector.fromArray(SPECIES, z, i);
                FloatVector z1 = FloatVector.fromArray(SPECIES, z, i + LANES);

                FloatVector p0 = vSpot.mul(z0.fma(vDiffusion, vDrift).lanewise(VectorOperators.EXP))
                        .sub(vStrike).max(vZero);
                FloatVector p1 = vSpot.mul(z1.fma(vDiffusion, vDrift).lanewise(VectorOperators.EXP))
                        .sub(vStrike).max(vZero);

                sum0 = sum0.add(p0);
                sum1 = sum1.add(p1);
            }

            for (; i < chunkEnd; i += LANES) {
                FloatVector z0 = FloatVector.fromArray(SPECIES, z, i);
                FloatVector p0 = vSpot.mul(z0.fma(vDiffusion, vDrift).lanewise(VectorOperators.EXP))
                        .sub(vStrike).max(vZero);
                sum0 = sum0.add(p0);
            }

            totalPayoff += sum0.add(sum1).reduceLanes(VectorOperators.ADD);
        }

        // Scalar tail loop for remaining 0..7 elements
        for (; i < count; i++) {
            float exponent = Math.fma(z[i], diffusion, drift);
            float finalPrice = stockPrice * (float) Math.exp(exponent);
            totalPayoff += Math.max(finalPrice - strikePrice, 0.0f);
        }

        return totalPayoff;
    }

    private static double sumAntitheticPayoffsVector(
            float stockPrice,
            float strikePrice,
            float drift,
            float diffusion,
            float[] z,
            int count) {

        int i = 0;
        int vecBound = SPECIES.loopBound(count);

        FloatVector vSpot = FloatVector.broadcast(SPECIES, stockPrice);
        FloatVector vStrike = FloatVector.broadcast(SPECIES, strikePrice);
        FloatVector vDrift = FloatVector.broadcast(SPECIES, drift);
        FloatVector vDiffusion = FloatVector.broadcast(SPECIES, diffusion);
        FloatVector vZero = FloatVector.zero(SPECIES);
        FloatVector vHalf = FloatVector.broadcast(SPECIES, 0.5f);

        double totalPairAvg = 0.0;

        while (i < vecBound) {
            int chunkEnd = Math.min(i + FLUSH_STRIDE, vecBound);
            FloatVector vSum = FloatVector.zero(SPECIES);

            for (; i < chunkEnd; i += LANES) {
                FloatVector vz = FloatVector.fromArray(SPECIES, z, i);
                FloatVector vDiffZ = vz.mul(vDiffusion);

                FloatVector posPrice = vSpot.mul(vDrift.add(vDiffZ).lanewise(VectorOperators.EXP));
                FloatVector negPrice = vSpot.mul(vDrift.sub(vDiffZ).lanewise(VectorOperators.EXP));

                FloatVector posPayoff = posPrice.sub(vStrike).max(vZero);
                FloatVector negPayoff = negPrice.sub(vStrike).max(vZero);

                vSum = vSum.add(posPayoff.add(negPayoff).mul(vHalf));
            }

            totalPairAvg += vSum.reduceLanes(VectorOperators.ADD);
        }

        for (; i < count; i++) {
            float dz = z[i] * diffusion;
            float posPrice = stockPrice * (float) Math.exp(drift + dz);
            float negPrice = stockPrice * (float) Math.exp(drift - dz);
            float payoffAvg = 0.5f * (Math.max(posPrice - strikePrice, 0.0f) + Math.max(negPrice - strikePrice, 0.0f));
            totalPairAvg += payoffAvg;
        }

        return totalPairAvg;
    }

    private static double accumulateAntitheticChunkStats(
            float stockPrice,
            float strikePrice,
            float drift,
            float diffusion,
            double discount,
            float[] z,
            int count,
            OnlineVariance globalStats) {

        int i = 0;
        int vecBound = SPECIES.loopBound(count);

        FloatVector vSpot = FloatVector.broadcast(SPECIES, stockPrice);
        FloatVector vStrike = FloatVector.broadcast(SPECIES, strikePrice);
        FloatVector vDrift = FloatVector.broadcast(SPECIES, drift);
        FloatVector vDiffusion = FloatVector.broadcast(SPECIES, diffusion);
        FloatVector vZero = FloatVector.zero(SPECIES);
        FloatVector vHalf = FloatVector.broadcast(SPECIES, 0.5f);

        // Compute undiscounted pair-average sum in double using vector lanes,
        // and centered M2 per chunk in double (Chan's merge avoids cancellation).
        float[] chunkSamples = new float[LANES];
        double totalPairAvg = 0.0;

        // First compute exact chunk mean via vector reduction (zero extra buffer)
        while (i < vecBound) {
            int subEnd = Math.min(i + FLUSH_STRIDE, vecBound);
            FloatVector vSum = FloatVector.zero(SPECIES);

            for (; i < subEnd; i += LANES) {
                FloatVector vz = FloatVector.fromArray(SPECIES, z, i);
                FloatVector vDiffZ = vz.mul(vDiffusion);
                FloatVector posPay = vSpot.mul(vDrift.add(vDiffZ).lanewise(VectorOperators.EXP))
                        .sub(vStrike).max(vZero);
                FloatVector negPay = vSpot.mul(vDrift.sub(vDiffZ).lanewise(VectorOperators.EXP))
                        .sub(vStrike).max(vZero);
                vSum = vSum.add(posPay.add(negPay).mul(vHalf));
            }
            totalPairAvg += vSum.reduceLanes(VectorOperators.ADD);
        }

        for (; i < count; i++) {
            float dz = z[i] * diffusion;
            float posPrice = stockPrice * (float) Math.exp(drift + dz);
            float negPrice = stockPrice * (float) Math.exp(drift - dz);
            totalPairAvg += 0.5f * (Math.max(posPrice - strikePrice, 0.0f) + Math.max(negPrice - strikePrice, 0.0f));
        }

        double chunkMeanDisc = discount * (totalPairAvg / count);
        float chunkMeanUndisc = (float) (totalPairAvg / count);
        FloatVector vMean = FloatVector.broadcast(SPECIES, chunkMeanUndisc);

        // Second pass stays completely in L1/L2 cache (zBuffer <= 64 KB) for centered M2
        double m2Undisc = 0.0;
        int j = 0;
        while (j < vecBound) {
            int subEnd = Math.min(j + FLUSH_STRIDE, vecBound);
            FloatVector vM2 = FloatVector.zero(SPECIES);

            for (; j < subEnd; j += LANES) {
                FloatVector vz = FloatVector.fromArray(SPECIES, z, j);
                FloatVector vDiffZ = vz.mul(vDiffusion);
                FloatVector posPay = vSpot.mul(vDrift.add(vDiffZ).lanewise(VectorOperators.EXP))
                        .sub(vStrike).max(vZero);
                FloatVector negPay = vSpot.mul(vDrift.sub(vDiffZ).lanewise(VectorOperators.EXP))
                        .sub(vStrike).max(vZero);
                FloatVector delta = posPay.add(negPay).mul(vHalf).sub(vMean);
                vM2 = delta.fma(delta, vM2);
            }
            vM2.intoArray(chunkSamples, 0);
            for (int lane = 0; lane < LANES; lane++) {
                m2Undisc += chunkSamples[lane];
            }
        }

        for (; j < count; j++) {
            float dz = z[j] * diffusion;
            float posPrice = stockPrice * (float) Math.exp(drift + dz);
            float negPrice = stockPrice * (float) Math.exp(drift - dz);
            double pairAvg = 0.5f * (Math.max(posPrice - strikePrice, 0.0f) + Math.max(negPrice - strikePrice, 0.0f));
            double d = pairAvg - chunkMeanUndisc;
            m2Undisc += d * d;
        }

        double m2Disc = discount * discount * m2Undisc;
        globalStats.merge(count, chunkMeanDisc, m2Disc);
        return totalPairAvg;
    }

    private static void accumulateStandardChunkStats(
            float stockPrice,
            float strikePrice,
            float drift,
            float diffusion,
            double discount,
            float[] z,
            int count,
            OnlineVariance globalStats) {

        int i = 0;
        int vecBound = SPECIES.loopBound(count);

        FloatVector vSpot = FloatVector.broadcast(SPECIES, stockPrice);
        FloatVector vStrike = FloatVector.broadcast(SPECIES, strikePrice);
        FloatVector vDrift = FloatVector.broadcast(SPECIES, drift);
        FloatVector vDiffusion = FloatVector.broadcast(SPECIES, diffusion);
        FloatVector vZero = FloatVector.zero(SPECIES);

        double totalPayoff = sumPayoffsVectorUnrolled(stockPrice, strikePrice, drift, diffusion, z, count);
        double chunkMeanDisc = discount * (totalPayoff / count);
        float chunkMeanUndisc = (float) (totalPayoff / count);
        FloatVector vMean = FloatVector.broadcast(SPECIES, chunkMeanUndisc);

        double m2Undisc = 0.0;
        float[] laneBuf = new float[LANES];

        while (i < vecBound) {
            int subEnd = Math.min(i + FLUSH_STRIDE, vecBound);
            FloatVector vM2 = FloatVector.zero(SPECIES);

            for (; i < subEnd; i += LANES) {
                FloatVector vz = FloatVector.fromArray(SPECIES, z, i);
                FloatVector pay = vSpot.mul(vz.fma(vDiffusion, vDrift).lanewise(VectorOperators.EXP))
                        .sub(vStrike).max(vZero);
                FloatVector delta = pay.sub(vMean);
                vM2 = delta.fma(delta, vM2);
            }
            vM2.intoArray(laneBuf, 0);
            for (int lane = 0; lane < LANES; lane++) {
                m2Undisc += laneBuf[lane];
            }
        }

        for (; i < count; i++) {
            float exponent = Math.fma(z[i], diffusion, drift);
            float finalPrice = stockPrice * (float) Math.exp(exponent);
            double d = Math.max(finalPrice - strikePrice, 0.0f) - chunkMeanUndisc;
            m2Undisc += d * d;
        }

        globalStats.merge(count, chunkMeanDisc, discount * discount * m2Undisc);
    }

    private static void validateOptionAndSimulations(OptionParameters option, int simulations) {
        if (option == null) {
            throw new IllegalArgumentException("Option parameters must not be null.");
        }
        if (simulations <= 0) {
            throw new IllegalArgumentException("Simulations must be greater than zero.");
        }
        validateFinitePositive(option.getStockPrice(), "Stock price");
        validateFinitePositive(option.getStrikePrice(), "Strike price");
        if (!Double.isFinite(option.getRiskFreeRate())) {
            throw new IllegalArgumentException("Risk-free rate must be finite.");
        }
        if (!Double.isFinite(option.getVolatility()) || option.getVolatility() < 0.0) {
            throw new IllegalArgumentException("Volatility must be finite and non-negative.");
        }
        if (!Double.isFinite(option.getTimeToMaturity()) || option.getTimeToMaturity() < 0.0) {
            throw new IllegalArgumentException("Time to maturity must be finite and non-negative.");
        }
    }

    private static void validateBatchInputs(
            double stockPrice,
            double strikePrice,
            double riskFreeRate,
            double volatility,
            double timeToMaturity,
            float[] z) {

        validateFinitePositive(stockPrice, "Stock price");
        validateFinitePositive(strikePrice, "Strike price");
        if (!Double.isFinite(riskFreeRate)) {
            throw new IllegalArgumentException("Risk-free rate must be finite.");
        }
        if (!Double.isFinite(volatility) || volatility < 0.0) {
            throw new IllegalArgumentException("Volatility must be finite and non-negative.");
        }
        if (!Double.isFinite(timeToMaturity) || timeToMaturity < 0.0) {
            throw new IllegalArgumentException("Time to maturity must be finite and non-negative.");
        }
        if (z == null || z.length == 0) {
            throw new IllegalArgumentException("Random draw array z must not be null or empty.");
        }
    }

    private static void validateFinitePositive(double value, String name) {
        if (!Double.isFinite(value) || value <= 0.0) {
            throw new IllegalArgumentException(name + " must be finite and positive.");
        }
    }

    private static void validateFiniteArray(float[] a, String name) {
        if (a == null) {
            throw new IllegalArgumentException(name + " must not be null.");
        }
    }

    public static void main(String[] args) {
        OptionParameters option = new OptionParameters(100.0, 100.0, 0.05, 0.20, 1.0);
        int simulations = 1_000_000;

        VectorPricingEngine w2 = new VectorPricingEngine();
        OptimizedVectorPricingEngine w3 = new OptimizedVectorPricingEngine();

        double bsPrice = BlackScholes.calculateCallPrice(option);
        double mcPrice = MonteCarlo.calculateCallPrice(option, simulations);
        VectorPricingEngine.PricingStats w2Stats = w2.calculateCallPriceWithStats(option, simulations);
        PricingStats w3StdStats = w3.calculateCallPriceStandardWithStats(option, simulations);
        PricingStats w3AntiStats = w3.calculateCallPriceWithStats(option, simulations);

        System.out.println("=================================================================");
        System.out.println("   PANAMAMATRIX WEEK 3 OPTIMIZED VECTOR PRICING ENGINE");
        System.out.println("=================================================================");
        System.out.printf(Locale.US, "Simulations          : %,d (chunk size: %,d floats)%n",
                simulations, DEFAULT_CHUNK_SIZE);
        System.out.printf(Locale.US, "Black-Scholes        : %.6f%n", bsPrice);
        System.out.printf(Locale.US, "finance.MonteCarlo   : %.6f (|diff| = %.6f)%n",
                mcPrice, Math.abs(mcPrice - bsPrice));
        System.out.printf(Locale.US, "Week 2 Vector        : %.6f +/- %.6f (95%% CI, SE=%.6f)%n",
                w2Stats.price(), w2Stats.ci95HalfWidth(), w2Stats.standardError());
        System.out.printf(Locale.US, "Week 3 Standard      : %.6f +/- %.6f (95%% CI, SE=%.6f)%n",
                w3StdStats.price(), w3StdStats.ci95HalfWidth(), w3StdStats.standardError());
        System.out.printf(Locale.US, "Week 3 Antithetic    : %.6f +/- %.6f (95%% CI, SE=%.6f)%n",
                w3AntiStats.price(), w3AntiStats.ci95HalfWidth(), w3AntiStats.standardError());
    }
}
