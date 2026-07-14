double widen(float f, char c) {
    double d = f + c;
    return d;
}

int main() {
    char c = 65.9;
    float f = .5;
    int x = (int) widen(f, c);
    printf("%d %c\n", x, c);
    return x;
}
