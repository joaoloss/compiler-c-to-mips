// Erro léxico: literal de char com dois caracteres ('\\n') e char vazio ('')
int main() {
    int a = 0;
    int aa = 00;
    char c1 = 'a';
    char wrong = '\\n';
    char c3 = '\x41';
    printf("Hello \"C\"\\n");
    char empty_wrong = '';
    return 0;
}
