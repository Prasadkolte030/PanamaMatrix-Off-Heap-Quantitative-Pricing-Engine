#ifdef _WIN32
#define EXPORT __declspec(dllexport)
#else
#define EXPORT
#endif

EXPORT int add_numbers(int a, int b) {
    return a + b;
}

EXPORT int multiply_numbers(int a, int b) {
    return a * b;
}
