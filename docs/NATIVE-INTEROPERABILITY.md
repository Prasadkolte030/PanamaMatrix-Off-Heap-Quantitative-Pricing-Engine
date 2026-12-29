# PanamaMatrix – Native C Interoperability

## 1. Introduction

Native C interoperability allows Java applications to call functions implemented in C. PanamaMatrix uses the Java Foreign Function & Memory API (FFM) to connect Java with native C code without using JNI wrappers.

The implementation uses JDK 24 and GCC.

## 2. Native C Implementation

The file `panamamatrix.c` contains four native functions:

1. `add_numbers()` – Adds two integers.
2. `multiply_numbers()` – Multiplies two integers.
3. `call_option_payoff()` – Calculates call option payoff.
4. `put_option_payoff()` – Calculates put option payoff.

## 3. Option Payoff Calculations

Call option payoff:

Call Payoff = max(Spot Price - Strike Price, 0)

Put option payoff:

Put Payoff = max(Strike Price - Spot Price, 0)

These formulas calculate intrinsic payoff at expiration, excluding premiums and transaction costs.

## 4. Java FFM Integration

The `NativeCalculator.java` class connects Java with the native C library.

The following FFM components are used:

- **Linker:** Creates native function call handles.
- **SymbolLookup:** Locates exported C functions in the DLL.
- **Arena:** Manages the native library's lifetime.
- **FunctionDescriptor:** Defines function parameter and return types.
- **MethodHandle:** Invokes the native functions from Java.

## 5. Compilation Process

Compile the C source using GCC:

```powershell
gcc -shared -o src/main/resources/native/panamamatrix.dll src/main/resources/native/panamamatrix.c
```

Compile the Java project:

```powershell
mvn clean compile
```

Run the Java calculator:

```powershell
java --enable-native-access=ALL-UNNAMED -cp target/classes com.panamamatrix.nativeinterop.NativeCalculator
```

## 6. Testing and Results

### Test Case 1: Addition and Multiplication

| Operation | Input | Result |
|---|---|---:|
| Addition | 10 + 20 | 30 |
| Multiplication | 10 × 20 | 200 |

### Test Case 2: Call Option

| Parameter | Value |
|---|---:|
| Spot price | 120 |
| Strike price | 100 |
| Call payoff | 20 |
| Put payoff | 0 |

### Test Case 3: Put Option

| Parameter | Value |
|---|---:|
| Spot price | 80 |
| Strike price | 100 |
| Call payoff | 0 |
| Put payoff | 20 |

All four native functions were successfully executed from Java.

## 7. Memory Management

The implementation uses `Arena.ofConfined()` to manage the lifetime of the native library lookup. The arena is closed automatically through try-with-resources.

## 8. Conclusion

The implementation successfully demonstrates Java-to-C native interoperability using the Project Panama FFM API. Native addition, multiplication and option payoff calculations were executed successfully without JNI wrappers.