# Java Foreign Function & Memory API (FFM)

## 1. Introduction

The Foreign Function & Memory API (FFM) allows Java programs to interact with native code written in languages such as C without using JNI wrappers.

This project uses the FFM API to call native C functions from Java.

The project uses JDK 24, where the FFM API is a finalized feature.

## 2. Important FFM Components

### Linker
The Linker connects Java code with native functions. It provides the downcall mechanism used to invoke C functions.

### SymbolLookup
SymbolLookup searches for native functions exported by a shared library. In this project, it locates `add_numbers` and `multiply_numbers`.

### Arena
Arena manages the lifetime of native resources. The project uses `Arena.ofConfined()` to manage the native library's lifetime.

### FunctionDescriptor
FunctionDescriptor describes the return type and parameter types of a native function.

### MethodHandle
A MethodHandle represents the callable native function and allows Java to invoke it.

## 3. Native C Functions

The file `src/main/resources/native/native_math.c` contains two functions:

- `add_numbers(int a, int b)` – returns the sum.
- `multiply_numbers(int a, int b)` – returns the product.

The C source is compiled into a Windows DLL using GCC.

## 4. Java Integration Process

1. Compile the C source into a DLL.
2. Load the DLL using `SymbolLookup.libraryLookup()`.
3. Create a native linker using `Linker.nativeLinker()`.
4. Define the function signatures using `FunctionDescriptor`.
5. Create downcall handles using `linker.downcallHandle()`.
6. Invoke the native functions from Java.

## 5. Build and Run

Compile the C source:

```powershell
gcc -shared -o src/main/resources/native/native_math.dll src/main/resources/native/native_math.c
```

Compile the Java project:

```powershell
mvn clean compile
```

Run the Java demonstration:

```powershell
java --enable-native-access=ALL-UNNAMED -cp target/classes com.panamamatrix.nativeinterop.NativeInteropDemo
```

## 6. Expected Output

```text
PANAMAMATRIX NATIVE DEMO
-----------------------
Addition Result: 30
Multiplication Result: 200
```

## 7. Conclusion

The demonstration shows how Java can call native C functions using the Foreign Function & Memory API without writing JNI wrappers.