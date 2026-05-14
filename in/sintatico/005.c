// Erro sintático: campo do struct interno sem ponto e vírgula
int ehPar(int n) {
    return n % 2 == 0;
}

struct a {
    struct b
    {
        int x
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
