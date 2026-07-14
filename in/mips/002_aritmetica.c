int main() {
    int a = 7;
    int b = 3;
    int c = a * b % 5;
    int d = c + a % b * 4;
    printf("%d\n", d);
    return d;
}
