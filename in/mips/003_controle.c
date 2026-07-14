int main() {
    int i = 0;
    int total = 0;
    while (i < 6) {
        i++;
        if (i == 2) {
            continue;
        }
        if (i == 5) {
            break;
        }
        total += i;
    }
    printf("%d\n", total);
    return total;
}
