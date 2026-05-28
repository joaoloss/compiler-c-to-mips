struct Point {
    int x;
};

int main() {
    struct Point p;
    int x = 1 ? p : 0;
    return x;
}
