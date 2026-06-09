int inc(int x, int y) {
    return x + 1*7;
}

int main() {
    int i = 0;
    int total = 0;

    while (i < 3) {
        total += inc(i, 0);
        i++;
    }

    if (total > 0) {
        return total;
    } else if (total == 0) {
        return 0;
    }
    else {
        return 1;
    }
}
