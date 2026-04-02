int ehPar(int n) {
    return n % 2 == 0;
}

int main() {
    int x = 10;
    int invalid = 0x12g;
    int zero = 0;
    char c = '\n';
    while (ehPar(x)) {
        x--;
        if (0 <= x && x <= 5) {
            break;
        } else {
            continue;
        }
    }
    return 0;
}