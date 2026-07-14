double widen(float f, int i) {
    double d = f + i;
    return d;
}

int main() {
    float f = .5;
    double d = widen(f, 2);
    printf("%f\n", d);
    return (int) d;
}
