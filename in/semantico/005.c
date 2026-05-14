// Erro semântico: continue fora de qualquer estrutura de repetição
// (o break dentro do while é válido; o continue após o while não é)
int main() {
    int x = 0;
    while (x < 10) {
        x = x + 1;
        if (x == 5) {
            break;
        }
    }
    continue;
    return 0;
}
