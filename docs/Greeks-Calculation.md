
# PanamaMatrix – Greeks Calculation

## 1. Introduction

Option Greeks are financial measurements used to
understand how an option price responds to changes
in market variables.

This module implements Delta and Gamma for European
call options using the Black-Scholes pricing model.

## 2. Delta Calculation

Delta measures the sensitivity of an option price
to changes in the underlying stock price.

Mathematical formula:

Delta = ∂C / ∂S

For a European call option:

Delta = N(d1)

### Numerical Implementation

The project calculates Delta using the central
finite-difference method.

Formula:

Delta ≈ [C(S + h) - C(S - h)] / (2h)

Where:

- C(S + h) = Option price after increasing stock price.
- C(S - h) = Option price after decreasing stock price.
- h = Small numerical step.

The implementation uses:

h = 0.01

### Implementation Steps

1. Read the original option parameters.
2. Increase the stock price by 0.01.
3. Decrease the stock price by 0.01.
4. Calculate both option prices using Black-Scholes.
5. Apply the central finite-difference formula.
6. Return the Delta value.

## 3. Gamma Calculation

Gamma measures how quickly Delta changes
when the underlying stock price changes.

Mathematical formula:

Gamma = ∂²C / ∂S²

For a European call option:

Gamma = N'(d1) / (S × σ × √T)

### Numerical Implementation

Gamma is calculated using the second-order
central finite-difference method.

Formula:

Gamma ≈ [C(S + h) - 2C(S) + C(S - h)] / h²

Where:

- C(S + h) = Option price at increased stock price.
- C(S) = Original option price.
- C(S - h) = Option price at decreased stock price.
- h = Numerical step size.

The implementation uses:

h = 0.01

### Implementation Steps

1. Read the original option parameters.
2. Calculate the original option price.
3. Calculate the option price with increased stock price.
4. Calculate the option price with decreased stock price.
5. Apply the second-order finite-difference formula.
6. Return the Gamma value.

## 4. Java Implementation

File:

OptionGreeks.java

Methods:

- calculateDelta(OptionParameters option)
- calculateGamma(OptionParameters option)

Both methods use:

BlackScholes.calculateCallPrice(option)

to obtain option prices.

## 5. Testing

File:

GreeksTest.java

The following test cases are included:

| Test Case | Expected Result |
|---|---|
| Delta is positive | Pass |
| Delta is less than one | Pass |
| Delta is approximately 0.637 | Pass |
| Gamma is positive | Pass |
| Gamma is approximately 0.0188 | Pass |
| Null Delta input | Exception |
| Null Gamma input | Exception |
| Zero maturity | Finite result |

## 6. Sample Parameters

| Parameter | Value |
|---|---:|
| Stock Price | 100 |
| Strike Price | 100 |
| Risk-Free Rate | 0.05 |
| Volatility | 0.20 |
| Time to Maturity | 1 year |
| Numerical Step | 0.01 |

Approximate theoretical results:

Delta ≈ 0.6368

Gamma ≈ 0.0188

Actual numerical results may vary slightly due to
the finite-difference step and numerical approximation.

## 7. Conclusion

Delta and Gamma provide important information about
the sensitivity and risk of European call options.

The PanamaMatrix finance module implements both
calculations using the Black-Scholes pricing model
and central finite-difference numerical methods.

JUnit tests are used to validate the calculations
and check important input conditions.
