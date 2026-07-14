# Compilador C to MIPS

Este repositório contém um compilador acadêmico para um subconjunto da linguagem C. O projeto atualmente implementa as fases de análise léxica, análise sintática, análise semântica, construção de uma AST tipada, interpretação dessa AST e geração de código MIPS.

A geração MIPS é a etapa final do projeto. Ela reaproveita o front-end já construído e usa a AST tipada como representação intermediária para emitir assembly executável no MARS.

## Visão Geral

O fluxo atual é:

```text
arquivo .c
  -> CLexer.g
  -> CParser.g
  -> parse tree do ANTLR
  -> SemanticChecker
  -> AST tipada
  -> DOT, Interpreter ou MIPS
```

Cada fase tem uma responsabilidade:

- `CLexer.g`: reconhece tokens da linguagem, como palavras-chave, identificadores, literais, operadores, comentários e pontuação.
- `CParser.g`: define a gramática sintática do subconjunto de C aceito pelo projeto.
- `src/checker/SemanticChecker.java`: percorre a parse tree, valida regras semânticas e constrói a AST.
- `src/typing`: modela os tipos semânticos usados pelo checker e pelos nós da AST.
- `src/ast`: define os nós da AST e o exportador para DOT.
- `src/code`: implementa a Entrega 06 com interpretador, pilha de temporários e memória.
- `src/mips`: implementa a Entrega 07 com geração de código MIPS.
- `src/App.java`: integra lexer, parser, checker, impressão opcional da AST, execução e geração MIPS.
- `makefile`: automatiza geração ANTLR, compilação Java, execução dos testes, DOT, interpretador e MIPS.

## Estrutura Do Repositório

```text
.
├── CLexer.g                 # gramática léxica ANTLR
├── CParser.g                # gramática sintática ANTLR
├── makefile                 # build, execução e geração DOT
├── tools/
│   └── antlr-4.13.2-complete.jar
├── src/
│   ├── App.java             # ponto de entrada
│   ├── ast/                 # nós da AST e AstDotPrinter
│   ├── checker/             # SemanticChecker
│   ├── code/                # interpretador da Entrega 06
│   ├── mips/                # gerador MIPS da Entrega 07
│   ├── parser/              # código gerado pelo ANTLR
│   └── typing/              # CType e TypeInfo
├── in/
│   ├── exec/                # testes do interpretador
│   ├── mips/                # testes do gerador MIPS
│   ├── valido/              # programas aceitos
│   ├── lexico/              # casos de erro léxico
│   ├── sintatico/           # casos de erro sintático
│   └── semantico/           # casos de erro semântico
└── out/                     # saídas geradas pelo make
```

`src/parser` e `out` são artefatos gerados. O `make clean` remove esses diretórios, além de `bin`.

## Pré-Requisitos

- Java JDK com `java` e `javac` no `PATH`.
- `make`.
- ANTLR 4.13.2 em `tools/antlr-4.13.2-complete.jar`.
- MARS 4.5 em `ast-example-expressions-minilang-codegen-mips/Mars4_5.jar` para executar os testes MIPS.

O caminho do ANTLR fica na variável `ANTLR_PATH` do `makefile`. Se o projeto for movido para outro computador, essa variável pode precisar ser ajustada.

## Comandos Principais

Gerar parser/lexer com ANTLR e compilar o projeto:

```bash
make
```

Rodar todos os casos de teste em `in/valido`, `in/lexico`, `in/sintatico` e `in/semantico`:

```bash
make run
```

Gerar DOT para todos os programas válidos:

```bash
make dot
```

Esse comando gera arquivos como:

```text
out/dot/valido/001.dot
out/dot/valido/002.dot
...
out/dot/valido/011.dot
```

Gerar DOT para um arquivo específico:

```bash
make dot FILE=in/valido/010.c OUT=ast.dot
```

Executar a AST de um arquivo específico:

```bash
make exec FILE=in/valido/001.c
```

Rodar os testes específicos do interpretador:

```bash
make test-exec
```

Gerar assembly MIPS para um arquivo:

```bash
make mips FILE=in/mips/002_aritmetica.c
```

Gerar e executar assembly MIPS no MARS:

```bash
make mips-run FILE=in/mips/002_aritmetica.c
```

Rodar os testes específicos do gerador MIPS:

```bash
make test-mips
```

Limpar artefatos gerados:

```bash
make clean
```

## Execução Manual

Depois de compilar, o programa pode ser executado diretamente:

```bash
java -cp bin:.:tools/antlr-4.13.2-complete.jar App in/valido/001.c
```

Por padrão, o `App` imprime as tabelas semânticas.

Para imprimir também a AST em DOT:

```bash
java -cp bin:.:tools/antlr-4.13.2-complete.jar App in/valido/001.c --ast 2> ast.dot
```

A AST é escrita no `stderr`. Isso preserva o comportamento antigo do `stdout`, usado para as tabelas.

Para executar o programa com o interpretador:

```bash
java -cp bin:.:tools/antlr-4.13.2-complete.jar App in/valido/001.c --run
```

Também é possível combinar DOT e execução:

```bash
java -cp bin:.:tools/antlr-4.13.2-complete.jar App in/valido/001.c --ast --run 2> ast.dot
```

Para gerar assembly MIPS:

```bash
java -cp bin:.:tools/antlr-4.13.2-complete.jar App in/valido/001.c --mips > program.asm
```

Também é possível combinar DOT e MIPS:

```bash
java -cp bin:.:tools/antlr-4.13.2-complete.jar App in/valido/001.c --ast --mips > program.asm 2> ast.dot
```

## Análise Léxica

A análise léxica está em `CLexer.g`. Ela transforma o texto do programa em tokens.

### Palavras-Chave

O lexer reconhece palavras-chave como:

```text
break, char, continue, double, else, false, float, if,
int, return, sizeof, struct, true, typedef, typeof, void, while
```

Nem todas as palavras-chave possuem suporte sintático completo no parser. Por exemplo, `typedef`, `typeof` e `sizeof` são reconhecidos como tokens, mas não formam construções completas na gramática atual.

### Identificadores

Identificadores seguem a regra:

```antlr
IDENTIFIER: NON_DIGIT (NON_DIGIT | DIGIT)*;
```

Isso permite nomes como:

```c
x
main
value1
_tmp
```

### Literais Inteiros

O lexer reconhece inteiros decimais, hexadecimais e octais:

```antlr
INTEGER_CONSTANT: DECIMAL_CONSTANT | HEX_CONSTANT | OCTAL_CONSTANT;
DECIMAL_CONSTANT: NON_ZERO_DIGIT DIGIT*;
HEX_CONSTANT: HEX_PREFIX HEX_DIGIT+;
OCTAL_CONSTANT: '0' OCTAL_DIGIT*;
```

Exemplos:

```c
12345
0x1A3f
0123
0
```

Todos esses literais entram no parser como `INTEGER_CONSTANT`. Na AST, todos viram `IntegerLiteralNode` com tipo `int`.

O projeto não implementa sufixos como `U`, `L` ou `LL`, nem escolhe automaticamente `long` ou `unsigned` com base no tamanho do literal.

### Literais Float

Floats são reconhecidos por:

```antlr
FLOAT_CONSTANT: (DIGIT* '.' DIGIT+ | DIGIT+ '.');
```

Exemplos aceitos:

```c
3.14
.5
5.
```

Na AST, esses literais viram `FloatLiteralNode` com tipo `float`.

### Literais Char E String

Chars aceitam caracteres simples, escapes simples e escapes hexadecimais:

```c
'a'
'\n'
'\x41'
```

Strings aceitam escapes simples e continuação de linha:

```c
"Hello\n"
"a\
b"
```

No recorte semântico atual, string literal só é permitido como argumento de função. Isso permite casos como:

```c
printf("Hi\n");
```

mas rejeita usos como:

```c
char c = "x";
"x" + 1;
```

### Operadores E Pontuação

O lexer reconhece:

```text
++ -- * / % + - ! < > <= >= == != && ||
= -= *= /= %= =
? : ; , . ( ) { } [ ]
```

Comentários de linha e bloco são ignorados:

```c
// comentario
/* comentario */
```

## Análise Sintática

A gramática sintática está em `CParser.g`. Ela usa os tokens de `CLexer.g` com:

```antlr
options {
  tokenVocab=CLexer;
}
```

O ponto de entrada é:

```antlr
program:
    translation_unit EOF
    ;
```

### Unidade De Tradução

Um programa é uma lista de declarações externas:

```antlr
translation_unit:
  external_declaration+
  ;

external_declaration:
    function_definition
    | declaration
    ;
```

Na prática, isso permite:

```c
int global;

int main() {
    return 0;
}
```

### Funções

Funções são definidas por:

```antlr
function_definition:
    type_specifier declarator compound_statement
    ;
```

Exemplo:

```c
int add(int a, int b) {
    return a + b;
}
```

O mesmo `declarator` é usado para variáveis simples e funções:

```antlr
declarator:
  IDENTIFIER
  | IDENTIFIER L_PAREN parameter_list? R_PAREN
  ;
```

### Declarações

Declarações aceitam tipo e lista de declaradores:

```antlr
declaration:
  type_specifier init_declarator_list? SEMICOLON
  ;
```

Exemplos:

```c
int x;
int x = 1;
int a, b, c;
float f = 3.14;
```

### Structs

A gramática aceita declaração de struct com corpo e referência por nome:

```antlr
struct_specifier:
  STRUCT IDENTIFIER? L_BRACE struct_declaration+ R_BRACE
  | STRUCT IDENTIFIER
  ;
```

Exemplo:

```c
struct Point {
    int x;
    float z;
};

struct Point p;
p.x = 10;
```

### Statements

`statement` representa comandos executáveis:

```antlr
statement:
  compound_statement
  | expression_statement
  | selection_statement
  | iteration_statement
  | jump_statement
  ;
```

Os statements suportados são:

- bloco `{ ... }`;
- expressão seguida de `;`, como `x = 1;`, `i++;`, `f(a);`;
- `if` com ou sem `else`;
- `while`;
- `break`;
- `continue`;
- `return` com ou sem expressão.

Um `expression_statement` existe porque uma expressão pode virar um comando quando recebe `;`:

```c
x = 10;     // AssignmentNode dentro de ExpressionStatementNode
printf();   // FunctionCallNode dentro de ExpressionStatementNode
;           // statement vazio
```

### Expressões E Precedência

A gramática organiza expressões por níveis de precedência:

```text
primary
postfix
unary
cast
multiplicative
additive
relational
equality
logical_AND
logical_OR
conditional
assignment
expression
```

Exemplo:

```c
int result = a + b * c;
```

A multiplicação é reduzida antes da soma. Na AST, isso aparece como:

```text
(int) +
  (int) a
  (int) *
    (int) b
    (int) c
```

Observação técnica: no estado atual, `multiplicative_expression` separa `*`/`/` e `%` em alternativas diferentes. Isso deixa o visitor claro (`visitMul_div` e `visitMod`), mas expressões misturando `%` com `*` ou `/` no mesmo nível de precedência podem precisar de revisão.

## Tipos

Os tipos estão em `src/typing`.

`CType` representa os tipos básicos:

```text
char, int, float, double, struct, void, string
```

`TypeInfo` envolve `CType` e adiciona informação nominal para structs:

```java
TypeInfo.struct("Point")
```

Isso permite diferenciar:

```c
struct Point
struct Other
```

e resolver campos como:

```c
p.x
p.z
```

### Tipos Aritméticos

O projeto considera aritméticos:

```text
char, int, float, double
```

Esses tipos podem participar de operações como:

```c
a + b
x - 1
f * 2.0
c < i
```

### Promoção E Conversão Aritmética

`CType` implementa duas regras principais:

1. Promoção inteira:

```text
char -> int
```

2. Conversão aritmética usual simplificada:

```text
double domina float
float domina int
int domina char
```

Exemplos:

```text
char + int    -> int
int + float   -> float
float + double -> double
```

### Conversões Implícitas

O checker permite conversões implícitas entre tipos aritméticos em atribuições, returns e argumentos de função. Isso inclui narrowing no recorte atual:

```c
char c = 97.8;   // aceito
int i = 2.5;     // aceito
```

Quando uma conversão é aceita e o tipo esperado é diferente do tipo produzido, a AST recebe um `ImplicitCastNode`.

Exemplo:

```c
float f = i + 2.5;
```

AST conceitual:

```text
Decl f : float
  (float) +
    (float) ImplicitCast
      (int) i
    (float) 2.5
```

### Cast Explícito

Casts escritos pelo programador usam `CastNode`:

```c
double d = (double)(c + i) + f;
```

Nesse caso, a AST diferencia:

```text
CastNode        # veio do código fonte
ImplicitCastNode # inserido pelo checker
```

### Void

`void` é aceito como tipo de retorno de função:

```c
void sayHi() {
    printf("Hi\n");
}
```

Mas variável `void` é rejeitada:

```c
void x; // erro semântico
```

Funções `void` não podem retornar valor:

```c
void f() {
    return 1; // erro
}
```

Funções não-void precisam retornar uma expressão:

```c
int f() {
    return; // erro
}
```

## Análise Semântica

O arquivo central é `src/checker/SemanticChecker.java`.

Ele estende:

```java
public class SemanticChecker extends CParserBaseVisitor<ASTNode>
```

Isso é a mudança arquitetural mais importante: cada método `visit...` percorre um trecho da parse tree, valida regras semânticas e retorna um nó da AST.

### Tabelas De Símbolos

O checker mantém uma pilha de escopos:

```java
private final Stack<SymbolTable> symbolsTablesStack = new Stack<>();
```

Cada `SymbolTable` guarda três namespaces:

```text
variables
functions
structs
```

Isso permite validar:

- variável já declarada no mesmo escopo;
- uso de identificador não declarado;
- chamada de função conhecida;
- referência a struct;
- acesso a campo de struct.

Blocos `{ ... }` criam novo escopo. A função também cria escopo para parâmetros e corpo.

### Fluxo Geral Do Checker

1. `visitProgram` cria o escopo global.
2. Cada `external_declaration` vira uma declaração global, protótipo ou definição de função.
3. Declarações calculam o tipo declarado com `typeFromSpecifier`.
4. Declaradores registram variáveis ou funções.
5. Inicializadores são visitados e comparados com o tipo esperado.
6. Funções registram assinatura, criam escopo local, registram parâmetros e visitam o corpo.
7. Blocos visitam cada `block_item`.
8. Statements validam contexto e constroem nós próprios.
9. Expressões são construídas de baixo para cima.

### Construção De Baixo Para Cima

Expressões são avaliadas de baixo para cima:

```c
float f = i + 2.5;
```

Primeiro o checker visita:

```text
i   -> VariableExpressionNode com tipo int
2.5 -> FloatLiteralNode com tipo float
```

Depois monta o `+`:

```text
int + float -> float
```

Como o resultado esperado para os dois lados é `float`, o lado `int` recebe `ImplicitCastNode`.

Por fim, a declaração compara o tipo produzido pela expressão com o tipo declarado da variável.

### Regras Semânticas Implementadas

O checker valida:

- identificador usado antes de ser declarado;
- variável duplicada no mesmo escopo;
- variável com tipo `void`;
- tipos incompatíveis em operadores;
- `%` apenas com tipos inteiros (`char` e `int`);
- `if`, `while`, `!` e ternário com condição escalar aritmética;
- `break` e `continue` apenas dentro de laços;
- `return` compatível com tipo de retorno da função;
- lado esquerdo atribuível em atribuição e `++/--`;
- acesso a campo apenas em struct;
- existência do campo acessado em uma struct conhecida;
- quantidade e tipo de argumentos de funções declaradas;
- string literal apenas como argumento de função.

### Simplificação Sobre Funções Não Declaradas

Chamadas diretas para funções não declaradas, como `printf`, são aceitas de forma simplificada. Quando a função não está na tabela de símbolos, o checker assume retorno `int`.

Isso permite:

```c
printf("Hi\n");
```

sem implementar `#include <stdio.h>` nem biblioteca padrão.

Em uma implementação mais rigorosa, `printf` seria cadastrado como built-in ou exigiria uma declaração/protótipo.

## AST

A AST fica no pacote `src/ast`.

A parse tree do ANTLR representa fielmente a gramática. Ela contém muitos nós intermediários, como:

```text
assignment_expression
conditional_expression
logical_OR_expression
logical_AND_expression
...
```

A AST própria elimina esses detalhes e mantém apenas a estrutura útil para as próximas fases:

```text
Program
  Function main -> int
    Block
      Decl x : int
        (int) +
          (int) 1
          (int) 2
      Return
        (int) x
```

### Classe Base

Todos os nós herdam de `ASTNode`.

Cada nó possui:

- linha de origem;
- `label()`, usado no DOT;
- `children()`, usado para percorrer e imprimir a árvore.

### ExpressionNode

Toda expressão herda de `ExpressionNode` e carrega um `TypeInfo`.

Isso significa que a árvore é tipada:

```text
(int) x
(float) +
(double) Call calc
(string) "Hi\n"
```

Essa decisão evita que fases futuras precisem recalcular tipos.

### Nós Estruturais

Principais nós estruturais:

- `ProgramNode`: raiz do programa.
- `FunctionDefinitionNode`: função com nome, retorno, parâmetros e corpo.
- `FunctionPrototypeNode`: protótipo de função.
- `ParameterNode`: parâmetro formal.
- `BlockNode`: bloco `{ ... }`.
- `DeclarationListNode`: várias declarações vindas de uma lista, como `int a, b, c;`.

### Nós De Declaração

- `VariableDeclarationNode`: variável declarada com ou sem inicialização.
- `StructDeclarationNode`: declaração de struct.
- `StructFieldNode`: campo dentro de uma struct.

Exemplo:

```c
struct Point {
    int x;
    float z;
};
```

AST conceitual:

```text
Struct Point
  Field x : int
  Field z : float
```

### Nós De Statement

Statements são comandos executáveis. Principais nós:

- `ExpressionStatementNode`: expressão usada como comando, como `x = 1;` ou `printf();`.
- `IfNode`: `if` com ou sem `else`.
- `WhileNode`: laço `while`.
- `ReturnNode`: retorno de função.
- `BreakNode`: `break`.
- `ContinueNode`: `continue`.

`ExpressionStatementNode` existe porque uma expressão e um comando não são a mesma coisa:

```c
x = 10   // expressão
x = 10;  // statement
```

### Nós De Expressão

Folhas:

- `VariableExpressionNode`
- `IntegerLiteralNode`
- `FloatLiteralNode`
- `CharLiteralNode`
- `StringLiteralNode`

Operadores binários:

- `AddNode`
- `SubNode`
- `MulNode`
- `DivNode`
- `ModNode`
- `LtNode`
- `GtNode`
- `LeNode`
- `GeNode`
- `EqNode`
- `NeNode`
- `LogicalAndNode`
- `LogicalOrNode`

Operadores unários:

- `UnaryPlusNode`
- `UnaryMinusNode`
- `LogicalNotNode`
- `PrefixIncrementNode`
- `PrefixDecrementNode`
- `PostfixIncrementNode`
- `PostfixDecrementNode`

Outras expressões:

- `AssignmentNode`: `=`, `+=`, `-=`, `*=`, `/=`, `%=`.
- `FunctionCallNode`: chamada de função.
- `StructFieldAccessNode`: acesso `p.x`.
- `TernaryNode`: operador `?:`.
- `CommaExpressionNode`: operador vírgula.
- `CastNode`: cast explícito.
- `ImplicitCastNode`: cast inserido pelo checker.

### FunctionCallNode

Uma chamada como:

```c
int x = add(1, 2);
```

pode aparecer no DOT como:

```text
(int) Call add
  (int) add
  (int) 1
  (int) 2
```

O primeiro filho `(int) add` não é argumento. Ele é o `callee`, isto é, a função que está sendo chamada. Os argumentos reais são `1` e `2`.

## Interpretação / Entrega 06

A Entrega 06 adiciona um interpretador para a AST tipada. Ele é a primeira versão de back-end do projeto: depois do front-end validar o programa, a AST é executada diretamente.

A implementação segue o roteiro do laboratório:

- `Interpreter`: percorre a AST em profundidade e executa cada nó.
- `DataStack`: guarda valores temporários durante a avaliação de expressões.
- `Memory`: mantém área global e frames locais para variáveis e parâmetros.
- `Value`: representa valores de execução com tipo, incluindo structs simples.

O interpretador executa a função `main`, cria frames para chamadas de função, passa parâmetros por valor, avalia expressões com a pilha e usa sinais internos para `return`, `break` e `continue`.

O suporte externo é propositalmente mínimo. Chamadas diretas a `printf` são tratadas como built-in para os exemplos do projeto, com strings, escapes simples e formatos básicos como `%d`, `%f`, `%c` e `%s`. Não há implementação de `scanf` nem biblioteca C completa.

Os testes próprios dessa etapa ficam em `in/exec` e podem ser executados com:

```bash
make test-exec
```

## Geração MIPS / Entrega 07

A Entrega 07 adiciona um back-end MIPS para a AST tipada. A estrutura segue a Aula 07: o front-end constrói a representação intermediária, e o back-end percorre essa representação para emitir código-alvo.

A implementação fica em `src/mips`:

- `MipsCodeGenerator`: percorre a AST e coordena a geração.
- `MipsEmitter`: acumula as seções `.data` e `.text`.
- `MipsLayout`: calcula tamanhos de tipos e offsets de campos de `struct`.
- `MipsFrame`: representa o frame de ativação de cada função.
- `MipsStringTable`: registra strings e constantes de ponto flutuante.
- `MipsLoopContext`: guarda labels de `break` e `continue`.

O gerador usa labels para `if`, `while`, `break`, `continue`, ternário e curto-circuito de `&&`/`||`. Expressões usam a pilha real do MIPS (`$sp`) para temporários, como no exemplo MiniLang de referência. Funções usam uma convenção interna simples com prólogo, epílogo, `$fp`, `$ra`, parâmetros empilhados e retorno em `$v0` ou `$f0`.

O alvo de execução é o MARS. O `printf` é tratado como built-in do compilador e convertido diretamente para syscalls:

- `%d` e `%i`: imprime inteiro.
- `%c`: imprime caractere.
- `%s`: imprime string.
- `%f`: imprime `float` ou `double`.
- `%%`: imprime `%`.

Exemplo de uso:

```bash
make mips FILE=in/mips/002_aritmetica.c
make mips-run FILE=in/mips/002_aritmetica.c
make test-mips
```

Os testes dessa etapa ficam em `in/mips`, e as saídas esperadas ficam em `out_expected/mips`.

## DOT

`AstDotPrinter` percorre a AST e gera um grafo DOT:

```text
digraph AST {
  n0 [label="Program"];
  n0 -> n1;
  ...
}
```

O DOT permite visualizar a AST com ferramentas como GraphViz ou visualizadores online.

O projeto gera DOT de duas formas:

```bash
make dot
```

gera todos os DOTs dos exemplos válidos em `out/dot/valido`.

```bash
make dot FILE=in/valido/001.c OUT=ast.dot
```

gera DOT de um arquivo específico.

O `makefile` atual não gera PNG automaticamente. Se o GraphViz estiver instalado, é possível converter manualmente:

```bash
dot -Tpng out/dot/valido/001.dot -o out/dot/valido/001.png
```

## Exemplos Recomendados Para Apresentação

### `in/valido/001.c`

Bom para mostrar a estrutura geral:

- várias funções;
- parâmetros;
- chamada de função;
- `if`;
- `while`;
- `return`;
- `printf`;
- declaração múltipla.

### `in/valido/008.c`

Melhor exemplo para tipagem:

- `char`, `int`, `float`, `double`;
- conversões implícitas;
- `ImplicitCastNode`;
- struct;
- acesso a campo;
- chamada com argumentos tipados;
- `if` e `while`.

### `in/valido/009.c`

Bom para expressões avançadas:

- cast explícito;
- ternário;
- atribuição composta `%=` ;
- retorno com expressão;
- combinação de tipos.

## Limitações E Decisões De Projeto

O projeto implementa um subconjunto de C. Algumas decisões foram simplificadas:

- Não há pré-processador (`#include`, `#define`, etc.).
- Não há arrays, ponteiros ou chamadas indiretas reais.
- A geração MIPS cobre o subconjunto aceito pelo front-end; não é uma ABI C completa.
- `printf` e outras funções não declaradas são assumidas como retorno `int`.
- Na execução/interpretação e na geração MIPS, apenas `printf` tem comportamento built-in.
- Literais inteiros sempre viram `int`, mesmo quando escritos em hexadecimal ou octal.
- Literais float sempre viram `float`; não há sufixos nem distinção completa de `double` literal.
- Conversões implícitas aritméticas aceitam narrowing.
- Strings são permitidas apenas como argumentos de função.
- O interpretador e o gerador MIPS são acadêmicos e não implementam heap real, ponteiros, arrays, `scanf` ou biblioteca padrão completa.

Essas simplificações são aceitáveis para o objetivo atual: construir um pipeline completo até AST tipada, interpretação e geração de código MIPS executável no MARS.

## Resumo Da Evolução Implementada

As principais mudanças feitas até esta etapa foram:

1. Separação clara entre lexer (`CLexer.g`) e parser (`CParser.g`).
2. Ampliação da gramática para declarações, funções, structs, statements e expressões.
3. Criação do sistema de tipos em `src/typing`.
4. Implementação de tabelas de símbolos por escopo no `SemanticChecker`.
5. Validação semântica de tipos, escopos, returns, loops, structs, chamadas e atribuições.
6. Criação de uma AST própria no pacote `src/ast`.
7. Mudança do `SemanticChecker` para retornar `ASTNode`.
8. Inserção explícita de `CastNode` e `ImplicitCastNode`.
9. Criação do `AstDotPrinter` para exportar a árvore em DOT.
10. Adição da flag `--ast` no `App`.
11. Atualização do `makefile` para gerar DOT individual ou todos os DOTs dos exemplos válidos.
12. Ajuste do `clean` para remover também `bin` e `out`, evitando problemas com artefatos antigos.
13. Implementação da Entrega 06 com interpretador, pilha de temporários, memória e flag `--run`.
14. Implementação da Entrega 07 com back-end MIPS, frames, layout de memória, labels, suporte a `printf` e flag `--mips`.

O resultado é um compilador que reconhece um subconjunto relevante de C, valida regras semânticas, produz uma representação intermediária útil, executa essa AST em um interpretador simples e gera assembly MIPS executável no MARS.
