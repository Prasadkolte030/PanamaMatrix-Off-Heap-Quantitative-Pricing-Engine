
# PanamaMatrix – Project Architecture

## 1. Project Overview

PanamaMatrix is an Off-Heap Quantitative Pricing Engine developed using Java 22. The project focuses on quantitative finance calculations and high-performance computing.

The system combines financial pricing algorithms, off-heap memory management, SIMD vector processing, and native C interoperability using Java's Project Panama APIs.

## 2. Project Objectives

- Develop a modular quantitative option-pricing engine.
- Implement European call option pricing using Monte Carlo simulation.
- Implement Black-Scholes pricing for comparison.
- Manage memory outside the Java heap using the Foreign Function & Memory API.
- Explore SIMD-based calculations using the Java Vector API.
- Integrate native C functions with Java using the Linker API.
- Validate performance and numerical accuracy.

## 3. Technology Stack

| Technology | Purpose |
|---|---|
| Java 22 | Main programming language |
| Maven | Build and dependency management |
| JUnit 5 | Unit and integration testing |
| Project Panama FFM API | Off-heap memory and native interoperability |
| Java Vector API | SIMD calculations |
| C | Native mathematical operations |
| Git and GitHub | Version control and collaboration |

## 4. System Architecture

The application is divided into the following modules:

### Application Layer

- `Main.java`
- Application entry point.
- Starts the engine execution workflow.

### Integration Layer

- `PricingIntegration.java`
- `EngineIntegration.java`

Responsible for coordinating the pricing module and other engine components.

### Finance Layer

- `OptionParameters.java`
- `PricingCalculator.java`
- `MonteCarlo.java`
- `BlackScholes.java`
- `OptionGreeks.java`

Responsible for option pricing and financial calculations.

### Memory Layer

- `OffHeapMemoryManager.java`
- `MemoryDemo.java`

Responsible for allocating, accessing, and releasing off-heap memory.

### Performance Layer

- `ScalarBenchmark.java`
- `VectorBenchmark.java`
- `VectorPricingEngine.java`
- `VectorizationDemo.java`

Responsible for SIMD calculations and performance comparison.

### Native Interoperability Layer

- `panamamatrix.c`
- `NativeInteropDemo.java`

Responsible for native C operations and Java integration.

## 5. Application Execution Flow

1. The application starts through `Main.java`.
2. `Main.java` invokes `EngineIntegration`.
3. `EngineIntegration` coordinates the available engine modules.
4. `PricingIntegration` prepares option parameters.
5. The finance module calculates option prices.
6. Monte Carlo and Black-Scholes results can be compared.
7. Off-heap, SIMD, and native modules are invoked when their integration is available.
8. The application reports the execution results.

## 6. Design Principles

- Modular architecture.
- Separation of responsibilities.
- Reusable interfaces.
- Input validation.
- Safe memory lifecycle management.
- Numerical consistency.
- Maintainable and testable code.

## 7. Conclusion

The architecture provides a structured foundation for combining quantitative finance calculations with high-performance Java features. Each module can be developed and tested independently before complete engine integration.

