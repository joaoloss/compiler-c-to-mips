// Erro sintático: struct aninhado sem campo nomeado combinado com protótipo de função
struct a {
    struct b
    {
        int x;
    };
    int y;
};

int ehPar(int n);

int main() {
    int x = 10;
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

int ehPar(int n) {
    return n % 2 == 0;
}
