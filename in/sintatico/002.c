// Erro sintático: struct aninhado sem nome de campo (gramática não suporta definição inline)
int ehPar(int n) {
    return n % 2 == 0;
}

struct a {
    struct b
    {
        int x;
    };
    int y;
};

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
