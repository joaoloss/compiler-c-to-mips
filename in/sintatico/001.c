// Erro sintático: "\\" fecha a string prematuramente, deixando "errado" como token solto
struct {
    int x, y;
    float z;
} Point;

int main() {
    printf("\n correto\
ola");
    printf("\\\" correto\n");
    printf("\\" errado\n");
    struct Point p1;
    p1.x = 10;
    p1.y = 023;
    p1.z = 3.14;
}
