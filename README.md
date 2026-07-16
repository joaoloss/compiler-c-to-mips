# Compilador C to MIPS

Compilador acadêmico para um subconjunto de C: análise léxica e sintática ([ANTLR](https://www.antlr.org/)), análise semântica com [AST](https://en.wikipedia.org/wiki/Abstract_syntax_tree) tipada, interpretação da AST e geração de assembly [MIPS](https://en.wikipedia.org/wiki/MIPS_architecture) executável no [MARS](https://dpetersanderson.github.io/).

```text
arquivo .c → CLexer → CParser → SemanticChecker → AST tipada → DOT / Interpreter / MIPS
```

---

## Estrutura

```text
.
├── CLexer.g / CParser.g     # gramáticas ANTLR
├── makefile
├── Mars4_5.jar              # simulador MARS
├── tools/antlr-4.13.2-complete.jar
├── src/
│   ├── App.java             # ponto de entrada (--ast, --run, --mips)
│   ├── ast/                 # nós da AST + AstDotPrinter
│   ├── checker/             # SemanticChecker
│   ├── code/                # interpretador
│   ├── mips/                # gerador MIPS
│   ├── parser/              # gerado pelo ANTLR
│   └── typing/              # CType, TypeInfo
├── in/
│   ├── valido/              # programas aceitos
│   ├── lexico/ sintatico/ semantico/   # casos de erro
│   ├── exec/                # testes do interpretador
│   └── mips/                # testes do gerador MIPS
├── out_expected/            # saídas esperadas dos testes
└── out/                     # saídas geradas pelo make
```

`src/parser`, `bin` e `out` são gerados; `make clean` remove esses diretórios.

---

## Pré-requisitos

- JDK (`java` / `javac`) e `make`
- ANTLR 4.13.2 em `tools/antlr-4.13.2-complete.jar`
- MARS 4.5 em `Mars4_5.jar` (raiz do repositório)
- Ajuste `ANTLR_PATH` no `makefile`.

---

## Comandos

```bash
make                          # gera parser/lexer e compila
make run                      # testes em in/{valido,lexico,sintatico,semantico}
make clean

make dot                      # DOT de todos os programas válidos → out/dot/valido/
make dot FILE=in/valido/001.c OUT=ast.dot

make exec FILE=in/valido/001.c
make test-exec                # in/exec vs out_expected/exec

make mips FILE=in/mips/002_aritmetica.c
make mips-run FILE=in/mips/002_aritmetica.c
make test-mips                # in/mips vs out_expected/mips (via MARS)
```

### Execução manual

```bash
java -cp bin:.:tools/antlr-4.13.2-complete.jar App in/valido/001.c
java -cp bin:.:tools/antlr-4.13.2-complete.jar App in/valido/001.c --ast 2> ast.dot
java -cp bin:.:tools/antlr-4.13.2-complete.jar App in/valido/001.c --run
java -cp bin:.:tools/antlr-4.13.2-complete.jar App in/valido/001.c --mips > program.asm
```

Por padrão o `App` imprime as tabelas semânticas. Com `--run` ou `--mips`, o stdout fica reservado à saída do programa ou ao assembly. A AST em DOT vai para o `stderr`. `--run` e `--mips` não podem ser usados juntos.

---

## Linguagem aceita

### Léxico (`CLexer.g`)

Palavras-chave, identificadores, literais (`int` decimal/hex/octal, `float`, `char`, string), operadores, pontuação e comentários. Tokens como `typedef`, `typeof` e `sizeof` existem no lexer, mas não têm construção completa no parser.

### Sintaxe (`CParser.g`)

- Declarações e definições de função, variáveis (com ou sem inicialização), structs
- Statements: bloco, expressão, `if`/`else`, `while`, `break`, `continue`, `return`
- Expressões com precedência usual: aritmética, relacional, lógica, ternário, atribuição (incluindo composta), cast, vírgula, `++`/`--`, acesso a campo (`p.x`)

### Tipos (`src/typing`)

`char`, `int`, `float`, `double`, `struct`, `void`, `string`. Promoção `char → int` e conversão aritmética usual (`double` > `float` > `int` > `char`). Conversões implícitas entre aritméticos (incluindo narrowing) inserem `ImplicitCastNode`; casts do código-fonte viram `CastNode`.

`void` só como retorno de função. Strings só como argumento de chamada (ex.: `printf`).

### Semântica (`SemanticChecker`)

Escopos empilhados com namespaces de variáveis, funções e structs. Valida declaração prévia, duplicatas, tipos em operadores/`return`/argumentos, `%` só em inteiros, condições escalares, `break`/`continue` em laços, campos de struct e L-values em atribuição e `++`/`--`.

Funções não declaradas (ex.: `printf`) são aceitas de forma simplificada, assumindo retorno `int`.

### AST (`src/ast`)

Árvore própria tipada, sem os nós intermediários da parse tree do ANTLR. Exportável em DOT via `AstDotPrinter` (`--ast` / `make dot`).

---

## Interpretador (`src/code`)

Percorre a AST e executa `main`: `Interpreter`, `DataStack` (temporários), `Memory` (global + frames) e `Value`. Parâmetros por valor; `return`/`break`/`continue` via controle interno. `printf` é built-in (`%d`, `%f`, `%c`, `%s`); sem `scanf` nem biblioteca C.

```bash
make test-exec
```

---

## Geração MIPS (`src/mips`)

Emite `.data` / `.text` a partir da AST tipada:


| Classe              | Papel                        |
| ------------------- | ---------------------------- |
| `MipsCodeGenerator` | percorre a AST               |
| `MipsEmitter`       | acumula seções               |
| `MipsLayout`        | tamanhos e offsets de struct |
| `MipsFrame`         | frame de ativação            |
| `MipsStringTable`   | strings e floats             |
| `MipsLoopContext`   | labels de `break`/`continue` |


Labels para `if`, `while`, ternário e curto-circuito de `&&`/`||`. Temporários na pilha (`$sp`); convenção simples com `$fp`/`$ra`, retorno em `$v0` ou `$f0`. `printf` vira syscalls do MARS.

```bash
make test-mips
```

---

## Limitações

Subconjunto acadêmico de C — sem pré-processador, arrays, ponteiros, heap ou ABI C completa. Literais inteiros são sempre `int`; literais float são sempre `float`. Na execução e na geração MIPS, só `printf` tem comportamento built-in.