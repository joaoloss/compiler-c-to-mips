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

4. Gerar a AST em DOT e PNG:

```bash
make dot FILE=in/valido/010.c
```

Também é possível escolher os nomes dos arquivos:

```bash
make dot FILE=in/valido/010.c OUT=ast.dot PNG=ast.png
```

Obs.: a geração do PNG exige o GraphViz instalado, pois usa o comando `dot`.

5. Para limpar artefatos gerados:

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

### Fluxo do verificador de tipos

O `SemanticChecker` é um visitor da parse tree gerada pelo ANTLR. Cada método `visit...` decide se apenas percorre os filhos, registra símbolos, ou constrói um nó da AST. O retorno dos visitors agora é um `ASTNode`; em expressões, o tipo fica dentro do próprio `ExpressionNode` como `TypeInfo`, que encapsula o `CType` básico e, no caso de structs, também o nome da struct. Isso é necessário para diferenciar `struct Point` de outra struct e para resolver campos como `p.x`.

O fluxo geral é:

1. `visitProgram` cria o escopo global e inicia a visita da árvore.
2. Declarações passam por `visitDeclaration`, que calcula o tipo declarado com `typeFromSpecifier`.
3. Declaradores registram variáveis ou protótipos:
   - `visitNon_initialized_declarator` registra variáveis sem inicialização ou protótipos de função.
   - `visitInitialized_declarator` registra a variável, visita a expressão inicializadora e valida se o valor pode ser convertido para o tipo declarado.
4. Funções passam por `visitFunction_definition`, que registra a função no escopo global, cria o escopo dos parâmetros, define `currentFuncReturnType` e visita o corpo.
5. Blocos passam por `visitCompound_statement`, que empilha e desempilha escopos locais.
6. Statements de controle validam contexto:
   - `visitSelection_statement` e `visitIteration_statement` verificam se a condição é escalar aritmética.
   - `visitJump_statement` valida `break`/`continue` dentro de laços e compara `return` com o tipo de retorno atual.
7. Expressões são avaliadas de baixo para cima:
   - literais e identificadores retornam nós tipados em `visitPrimary_expression`;
   - chamadas, acesso a campo e `++/--` são tratados em `visitPostfix_expression`;
   - unários e casts são tratados em `visitUnary_expression` e `visitCast_expression`;
   - operadores binários combinam o tipo dos nós filhos usando `arithmeticResult`, `moduloResult` ou validações específicas;
   - atribuições são tratadas em `visitAssignment_expression`, que valida se o lado esquerdo é atribuível, se o lado direito é compatível e cria o `AssignmentNode`.

As funções auxiliares centralizam as decisões de tipagem:

- `canImplicitlyConvert` define quando atribuição, `return` e argumento de função são aceitos. No recorte atual, qualquer conversão entre tipos aritméticos é aceita, inclusive narrowing.
- `arithmeticResult` aplica a conversão aritmética usual para `+`, `-`, `*`, `/` e comparações.
- `moduloResult` restringe `%` a `char` e `int`.
- `checkScalarCondition` valida condições de `if`, `while`, `!` e ternário.
- `typeError` padroniza mensagens com `LHS` e `RHS`, isto é, lado esquerdo e lado direito do operador.

Em resumo, o checker registra nomes descendo pela árvore, mas constrói nós tipados voltando das expressões filhas para as expressões pai. Quando uma expressão pai combina dois tipos incompatíveis, ou quando um statement usa um tipo inválido no seu contexto, o checker interrompe a execução com `SEMANTIC ERROR`.

## Construção da AST

A nova etapa adiciona uma AST própria no pacote `ast`. Diferente da parse tree do ANTLR, que representa todas as regras gramaticais reconhecidas, a AST guarda somente a estrutura útil para as próximas fases do compilador: declarações, funções, blocos, statements e expressões já tipadas.

O `SemanticChecker` agora retorna `ASTNode`. Isso significa que a análise semântica e a construção da AST acontecem juntas: se um programa passa pelas verificações, a árvore resultante já contém os nós tipados. O tipo antes propagado diretamente no retorno dos visitors agora fica dentro de cada `ExpressionNode`, usando `TypeInfo`.

Conversões implícitas aceitas pela tipagem são materializadas com `ImplicitCastNode`. Por exemplo, em `float x = 1 + 2.5;`, o inteiro `1` aparece convertido para `float` antes da soma. Casts escritos no código, como `(double)x`, usam `CastNode`.

Por padrão, a execução continua imprimindo apenas as tabelas semânticas. A flag `--ast` imprime a AST em formato DOT no `stderr`, preservando o `stdout` antigo:

```bash
java -cp bin:.:tools/antlr-4.13.2-complete.jar App in/valido/010.c --ast 2> ast.dot
```

Ou pelo `makefile`, já gerando DOT e PNG:

```bash
make dot FILE=in/valido/010.c OUT=ast.dot PNG=ast.png
```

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
