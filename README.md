# Compilador C to MIPS

Projeto acadêmico para análise léxica de código C usando ANTLR 4.13.2 como ferramenta de geração automática de scanner a partir da especificação dos tokens e suas expressões.

## Visão técnica

- Gramática léxica em `c_grammar.g`.
- Código gerado pelo ANTLR em `lexer/`.
- Casos de teste de entrada em `in/*.c`.
- Saída de tokens em `out/*.tokens`.

## Pré-requisitos

- Java JDK (com `java` e `javac` no PATH).
- `make`.
- ANTLR 4.13.2 (`antlr-4.13.2-complete.jar`) em `tools/`.

Obs.: [Link direto de download para o ANTLR 4.13.2](https://www.antlr.org/download/antlr-4.13.2-complete.jar)

## Build e execução

1. Alterar a variável `ANTLR_PATH` do `makefile` para o caminho absoluto do `antlr-4.13.2-complete.jar`.

2. Gerar lexer e compilar classes Java:

```bash
make
```

3. Processar arquivos em `in/` e gerar tokens em `out/`:

```bash
make run
```

4. Para limpar artefatos gerados:

```bash
make clean
```

## Análise semântica e tipagem

O `SemanticChecker` implementa um recorte simplificado da tipagem de C usando apenas os tipos e operadores descritos em `CLexer.g` e `CParser.g`.

- Tipos aritméticos aceitos: `char`, `int`, `float` e `double`.
- Operações aritméticas usam promoção inteira (`char` vira `int`) e conversão aritmética usual: `double` domina `float`, e `float` domina `int`.
- Atribuições, `return` e argumentos de funções declaradas aceitam conversões aritméticas implícitas inclusive com narrowing. Por exemplo, `char c = 97.8;` é aceito.
- O operador `%` só aceita inteiros após promoção, então `char % int` é aceito e `float % int` é erro.
- `struct` não participa de operações aritméticas, relacionais ou lógicas. Acesso a campo por `.` é tipado pelo campo declarado, como `p.x = 10;`.
- Literais de string são permitidos apenas como argumentos de chamadas, mantendo casos como `printf("Hi\n");`. Usos como `char c = "x";` ou `"x" + 1` são erros.

Exemplos válidos:

```c
float x = 1 + 2.5;
double y = x + 3.0;
char c = 97.8;
if (c < 128) { printf("ok\n"); }
```

Exemplos inválidos:

```c
float x = 3.5 % 2;
struct Point p;
int y = p + 1;
char c = "x";
```
