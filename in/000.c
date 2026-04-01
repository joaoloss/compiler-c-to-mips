int add(int a, int b) {
    return a + b;
}

void sayHi() {
    printf("Hi\n");
}

int main() {
    int x = add(1, 2);
    if (x > 0) { sayHi(); }
    while (x > 0) { x = x - 1; }
    return 0;
}
