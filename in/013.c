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
    int invalid = 0x12AABcdef;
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
    
    printf("teste \
teste");

    return 0;
}

int ehPar(int n) {
    return n % 2 == 0;
}