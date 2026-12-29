
#ifdef _WIN32
#define EXPORT __declspec(dllexport)
#else
#define EXPORT
#endif

// Addition of two numbers
EXPORT int add_numbers(int a, int b) {
    return a + b;
}

// Multiplication of two numbers
EXPORT int multiply_numbers(int a, int b) {
    return a * b;
}

// European-style call option payoff
EXPORT double call_option_payoff(double spot, double strike) {
    return (spot > strike) ? (spot - strike) : 0.0;
}

// European-style put option payoff
EXPORT double put_option_payoff(double spot, double strike) {
    return (strike > spot) ? (strike - spot) : 0.0;
}
