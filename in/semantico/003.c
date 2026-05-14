// Erro semântico: função 'add' chamada com 3 argumentos, mas declarada com 2
int add(int a, int b) {
    return a + b;
}

int main() {
    int x = add(1, 2, 3);
    return 0;
}
