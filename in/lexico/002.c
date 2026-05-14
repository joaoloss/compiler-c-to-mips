// Erro léxico: dígito inválido em literal hexadecimal (0x1G) e octal (09)
int main() {
    int x = 0x1G;
    int y = 09;
    printf("Value: %d %d\n", x, y);
    return 0;
}
