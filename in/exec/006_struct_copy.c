struct Point {
    int x;
    int y;
};

int main() {
    struct Point a;
    struct Point b;

    a.x = 1;
    a.y = 2;
    b = a;
    a.x = 7;

    printf("%d %d %d %d\n", a.x, a.y, b.x, b.y);
    return b.x + b.y;
}