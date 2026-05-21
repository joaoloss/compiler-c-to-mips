struct Point {
    int x;
    float z;
};

double widen(float f, char c) {
    double d = f + c;
    return d;
}

int takesInt(int value) {
    return value;
}

int main() {
    char c = 97.8;
    int i = c + 2;
    float f = i + 2.5;
    double d = f + 3.;
    struct Point p;
    p.x = takesInt(c);
    p.z = d;
    if (c < i) { printf("types\n"); }
    while (p.x > 0) { p.x -= 1; }
    return widen(f, c);
}
