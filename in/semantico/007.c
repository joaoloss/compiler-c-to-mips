int main() {
    int x = 0;
    while (x == 0) {
        int y = 1;
        int a = y; // Válido: variável y é visível dentro do bloco while
    }
    x = y; // Erro semântico: variável y não é visível fora do bloco while
    return 0;
}