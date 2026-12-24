
# Financial Mathematics – PanamaMatrix

## 1. Introduction

PanamaMatrix is an Off-Heap Quantitative Pricing Engine developed using Java. The project focuses on financial option pricing, Monte Carlo simulation, Black-Scholes mathematical models, and high-performance computing.

This document explains the financial concepts and mathematical formulas used in the pricing engine.

## 2. Basic Financial Concepts

### 2.1 Stock Price (S)

The current market price of the underlying stock or asset.

Example:
S = 100

### 2.2 Strike Price (K)

The fixed price at which the holder of an option can buy the underlying asset.

Example:
K = 100

### 2.3 Risk-Free Interest Rate (r)

The theoretical rate of return on an investment with negligible risk over a specific period.

Example:
r = 0.05 (5%)

### 2.4 Volatility (σ)

Volatility measures how much the stock price changes over time.

Example:
σ = 0.20 (20%)

### 2.5 Time to Maturity (T)

The remaining time until the option expires, expressed in years.

Example:
T = 1 year

## 3. European Call Option

A European call option gives the holder the right, but not the obligation, to buy an underlying asset at a predetermined strike price on the expiration date.

The payoff of a European call option is:

Payoff = max(S_T - K, 0)

Where:

- S_T = Stock price at maturity
- K = Strike price
- max() = Selects the larger of the two values

Example:

If the final stock price is 120 and the strike price is 100:

Payoff = max(120 - 100, 0)
Payoff = 20

If the final stock price is 90:

Payoff = max(90 - 100, 0)
Payoff = 0

## 4. Monte Carlo Simulation

### 4.1 Introduction

Monte Carlo simulation is a numerical method that uses random numbers to estimate the price of financial derivatives.

It generates many possible future stock prices and calculates the average option payoff.

### 4.2 Geometric Brownian Motion (GBM)

The stock price is modeled using Geometric Brownian Motion.

The mathematical model is:

S_T = S_0 × exp[(r - σ²/2)T + σ√T × Z]

Where:

- S_0 = Initial stock price
- r = Risk-free interest rate
- σ = Volatility
- T = Time to maturity
- Z = Standard normal random variable
- exp() = Exponential function

### 4.3 Monte Carlo Pricing Formula

The European call option price is estimated using:

C = e^(-rT) × (1/N) × Σ max(S_T(i) - K, 0)

Where:

- C = Estimated call option price
- N = Number of simulations
- r = Risk-free interest rate
- T = Time to maturity
- S_T(i) = Simulated stock price for simulation i
- K = Strike price
- e^(-rT) = Discount factor

### 4.4 Monte Carlo Algorithm

1. Read the option parameters.
2. Validate the input values.
3. Generate a standard normal random number.
4. Calculate the future stock price using GBM.
5. Calculate the call option payoff.
6. Repeat the process for N simulations.
7. Calculate the average payoff.
8. Discount the average payoff to its present value.
9. Return the estimated option price.

### 4.5 Advantages

- Supports complex financial models.
- Uses random simulations to estimate prices.
- Can be extended to multiple underlying assets.
- Useful when analytical pricing formulas are unavailable.

### 4.6 Limitations

- Requires many simulations for better accuracy.
- Results contain sampling error.
- Execution time increases with simulation count.

## 5. Black-Scholes Model

### 5.1 Introduction

The Black-Scholes model is a mathematical model used to calculate the theoretical price of European options.

It provides an analytical solution for European call and put options under specific assumptions.

### 5.2 Black-Scholes Call Option Formula

C = S_0 × N(d1) - K × e^(-rT) × N(d2)

Where:

- C = European call option price
- S_0 = Current stock price
- K = Strike price
- r = Risk-free interest rate
- T = Time to maturity
- N() = Standard normal cumulative distribution function

### 5.3 Calculation of d1 and d2

d1 = [ln(S_0/K) + (r + σ²/2)T] / (σ√T)

d2 = d1 - σ√T

Where:

- ln() = Natural logarithm
- σ = Volatility

### 5.4 Standard Normal Cumulative Distribution Function

N(x) represents the probability that a standard normal random variable is less than or equal to x.

It is calculated mathematically as:

N(x) = (1 / √(2π)) × ∫ from -∞ to x of e^(-t²/2) dt

In Java, this value can be approximated using a numerical approximation.

### 5.5 Advantages

- Provides fast theoretical pricing.
- Does not require repeated random simulations.
- Useful as a reference for validating Monte Carlo results.

### 5.6 Limitations

- Assumes constant volatility and risk-free interest rate.
- Assumes continuous trading and no transaction costs.
- Designed for European options under its standard assumptions.
- Actual market conditions may differ from model assumptions.

## 6. Monte Carlo vs Black-Scholes

| Feature | Monte Carlo | Black-Scholes |
|---|---|---|
| Method | Numerical simulation | Analytical formula |
| Random numbers | Required | Not required |
| Execution | Depends on simulation count | Generally fast |
| Accuracy | Statistical estimate | Model-based theoretical result |
| Main use | Simulation and complex models | European option pricing |

Both methods are implemented in the PanamaMatrix finance package.

## 7. Example Calculation

Consider the following option parameters:

| Parameter | Value |
|---|---:|
| Stock price (S) | 100 |
| Strike price (K) | 100 |
| Risk-free rate (r) | 0.05 |
| Volatility (σ) | 0.20 |
| Time to maturity (T) | 1 year |
| Simulations (N) | 100,000 |

Expected Black-Scholes call price:

Approximately 10.4506

The Monte Carlo estimate should be close to the Black-Scholes result when a sufficiently large number of simulations is used.

The exact Monte Carlo result may vary with the random samples and simulation count.

## 8. Java Implementation

The following Java classes implement the financial mathematics described in this document:

- OptionParameters.java
- MonteCarlo.java
- BlackScholes.java

Package name:

com.panamamatrix.finance

### Responsibilities

OptionParameters.java:
Stores and validates the financial option parameters.

MonteCarlo.java:
Generates simulated future stock prices and estimates the call option price.

BlackScholes.java:
Calculates the theoretical European call option price.

## 9. Role in PanamaMatrix

The financial engine provides the pricing foundation for the PanamaMatrix project.

The Monte Carlo and Black-Scholes implementations can later be integrated with:

- Project Panama Foreign Function & Memory API.
- Off-heap memory management.
- Java Vector API and SIMD processing.
- Native C integration.
- Performance benchmarking.

These optimizations aim to improve the processing efficiency of financial calculations.

## 10. Conclusion

This document describes the mathematical foundation of the PanamaMatrix financial pricing engine.

Monte Carlo simulation estimates option prices using random stock-price simulations, while the Black-Scholes model provides a theoretical reference price.

Together, these implementations establish the baseline financial engine for future optimization using Java high-performance computing technologies.

---

**Project:** PanamaMatrix – Off-Heap Quantitative Pricing Engine

**Module:** Financial Mathematics and Option Pricing

**Contributor:** Prachi

**Technology:** Java
