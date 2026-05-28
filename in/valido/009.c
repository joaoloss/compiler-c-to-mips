double calc(char c, int i, float f) {
    double d = (double)(c + i) + f;
    int x = c ? i : c;
    x %= 2;
    return d + x;
}

int main() {
    char c = 'A';
    float f = .5;
    double d = calc(c, 3, f);
    return d;
}
