struct Point {
    int x;
};

int takesInt(int value) {
    return value;
}

int main() {
    struct Point p;
    return takesInt(p);
}
