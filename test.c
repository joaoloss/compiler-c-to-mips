#include <stdio.h>
#include <stdlib.h>

int main() {
    int x = 1;
    int y = (x++, x > 1 ? x : 0);
    printf("%d %d\n", x, y);
    return y;
}



