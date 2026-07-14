struct Point {
    int x;
    float y;
};

int main() {
    struct Point p;
    p.x = 2;
    p.y = 3.5;
    p.x += 4;
    printf("%d\n", p.x);
    return p.x;
}
