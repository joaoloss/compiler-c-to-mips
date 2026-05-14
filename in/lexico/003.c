// Erro léxico: sequência de escape inválida ('\z') e string não fechada
int main() {
    char bad = '\z';
    printf("bad escape\n);
    return 0;
}
