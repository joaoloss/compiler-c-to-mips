# Documentacao Tecnica - Entrega 07: Geracao De Codigo MIPS

## Objetivo Da Entrega

A Entrega 07 adiciona a etapa final do compilador: **geracao de codigo MIPS executavel no MARS**.

Antes desta entrega, o compilador ja fazia:

```text
arquivo .c
  -> lexer
  -> parser
  -> SemanticChecker
  -> AST tipada
  -> DOT ou interpretador
```

Depois desta entrega, o fluxo passa a ter tambem:

```text
arquivo .c
  -> lexer
  -> parser
  -> SemanticChecker
  -> AST tipada
  -> MIPS .asm
  -> MARS
```

Ou seja, a AST tipada continua sendo a representacao intermediaria do projeto. A nova etapa apenas adiciona um back-end que percorre essa AST e emite assembly MIPS.

Essa decisao segue a ideia da Aula 07 do professor:

- o front-end analisa e valida o programa;
- o back-end recebe uma representacao intermediaria;
- o back-end gera codigo para uma arquitetura alvo;
- comandos de controle viram labels e jumps;
- variaveis deixam de ser apenas nomes e passam a ser enderecos reais;
- chamadas de funcao usam frames de ativacao.

## O Que Foi Adicionado

Foram adicionados:

- flag `--mips` no `App`;
- pacote `src/mips`;
- alvos `make mips`, `make mips-run` e `make test-mips`;
- pasta `in/mips` com testes da Entrega 07;
- pasta `out_expected/mips` com saidas esperadas;
- documentacao no `README.md`;
- este documento tecnico.

O interpretador da Entrega 06 foi mantido. Ele continua servindo como execucao direta da AST e tambem como referencia conceitual para o codegen.

## Fluxo Atual Completo

### 1. Entrada

O usuario chama, por exemplo:

```bash
make mips FILE=in/mips/002_aritmetica.c
```

ou diretamente:

```bash
java -cp bin:.:tools/antlr-4.13.2-complete.jar App in/mips/002_aritmetica.c --mips
```

### 2. Front-End

O `App` executa o mesmo front-end das entregas anteriores:

1. `CLexer` transforma caracteres em tokens.
2. `CParser` transforma tokens em parse tree.
3. `SemanticChecker` valida escopos, tipos, returns, chamadas, structs e loops.
4. `SemanticChecker` constroi uma AST tipada.

Nada disso foi duplicado no back-end MIPS.

### 3. Back-End MIPS

Quando a flag `--mips` esta presente, o `App` chama:

```java
new MipsCodeGenerator().generate((ProgramNode) ast)
```

O resultado e uma string com o assembly MIPS completo. Essa string e impressa em `stdout`.

### 4. Saida

O assembly gerado segue a estrutura:

```asm
.data
  strings
  globais

.text
.globl main

main:
  prologo
  corpo
  epilogo

outra_funcao:
  prologo
  corpo
  epilogo
```

O `make mips-run` salva esse assembly em `out/mips/*.asm` e executa no MARS.

## Arquivos Alterados Fora Do Pacote MIPS

### `src/App.java`

O `App` agora aceita tres flags principais:

- `--ast`: imprime a AST em DOT no `stderr`;
- `--run`: executa a AST com o interpretador;
- `--mips`: gera assembly MIPS no `stdout`.

O `App` impede usar `--run` e `--mips` juntos, porque uma opcao executa a AST diretamente e a outra gera assembly. As duas competiriam pelo significado da execucao.

Tambem foi ajustado o comportamento das tabelas semanticas:

- sem `--run` e sem `--mips`, as tabelas continuam sendo impressas;
- com `--run`, o `stdout` pertence ao programa interpretado;
- com `--mips`, o `stdout` pertence ao assembly gerado.

Isso evita misturar tabelas semanticas com a saida do programa ou com o `.asm`.

### `makefile`

O `makefile` passou a compilar tambem:

```make
src/mips/*.java
```

Novas variaveis:

```make
MARS_JAR=ast-example-expressions-minilang-codegen-mips/Mars4_5.jar
MIPS_OUT_DIR=out/mips
MIPS_EXPECTED_DIR=out_expected/mips
```

Novos alvos:

```bash
make mips FILE=...
```

Gera assembly MIPS. Se `OUT` for informado, grava no caminho escolhido. Caso contrario, grava em `out/mips/<nome>.asm`.

```bash
make mips-run FILE=...
```

Gera o `.asm` e executa no MARS.

```bash
make test-mips
```

Executa todos os casos em `in/mips`, gera `.asm`, roda no MARS, grava a saida real em `out/mips` e compara com `out_expected/mips`.

O alvo `test-mips` tambem remove uma linha final vazia que o MARS adiciona na execucao em linha de comando. Isso deixa os arquivos esperados mais legiveis.

### `README.md`

O README foi atualizado para refletir que o projeto agora tambem gera MIPS.

Foram adicionados:

- explicacao da Entrega 07;
- comandos `--mips`, `make mips`, `make mips-run`, `make test-mips`;
- descricao do pacote `src/mips`;
- observacoes sobre MARS;
- limitacoes atualizadas.

## Pacote `src/mips`

O pacote `src/mips` e o novo back-end da Entrega 07.

Ele foi separado do pacote `src/code` de proposito:

- `src/code` continua representando a Entrega 06, o interpretador;
- `src/mips` representa a Entrega 07, o gerador de codigo.

Essa separacao deixa claro que sao dois back-ends diferentes para a mesma AST.

## `MipsCodeGenerator.java`

Essa e a classe principal do back-end MIPS.

Ela recebe um `ProgramNode`, percorre a AST e devolve uma string com o assembly MIPS completo.

### Campos Principais

```java
private MipsEmitter emitter;
private MipsStringTable constants;
private MipsLayout layout;
```

Esses objetos representam o estado do gerador:

- `emitter`: escreve `.data` e `.text`;
- `constants`: registra strings e floats usados no programa;
- `layout`: calcula tamanhos e offsets de structs.

```java
private final Map<String, FunctionDefinitionNode> functions;
private final Map<String, MipsLocation> globals;
private final List<VariableDeclarationNode> globalDeclarations;
private final Map<String, MipsFrame> frames;
```

Essas colecoes guardam o que foi descoberto na primeira passada:

- funcoes globais;
- variaveis globais;
- declaracoes globais com inicializadores;
- frames calculados para cada funcao.

```java
private final Deque<Map<String, MipsLocation>> scopes;
private final Deque<MipsLoopContext> loops;
private MipsFrame currentFrame;
```

Esses campos sao usados durante a emissao de codigo:

- `scopes`: pilha de escopos ativos;
- `loops`: pilha de loops ativos para `break` e `continue`;
- `currentFrame`: frame da funcao que esta sendo gerada.

### `generate(ProgramNode program)`

Metodo publico principal.

Fluxo:

1. cria `MipsEmitter`;
2. cria tabela de constantes;
3. cria layout;
4. limpa estados anteriores;
5. coleta declaracoes globais;
6. emite dados globais;
7. calcula frames;
8. emite codigo `.text`;
9. retorna o assembly final.

Ele e chamado pelo `App` quando `--mips` esta ativo.

### `collectDeclarations(List<ASTNode> nodes)`

Faz a primeira passada sobre as declaracoes globais.

Essa passada registra:

- structs em `MipsLayout`;
- funcoes em `functions`;
- variaveis globais em `globals`;
- declaracoes globais em `globalDeclarations`.

Isso e necessario porque uma funcao pode chamar outra funcao declarada depois no arquivo.

### `emitGlobalData()`

Emite a parte `.data` das variaveis globais.

Exemplos:

```asm
g_x: .word 0
g_f: .float 0.0
g_d: .double 0.0
g_p: .space 8
```

Para structs, o gerador reserva bytes com `.space`, porque struct e uma regiao de memoria composta por campos.

### `buildFrames()`

Cria um `MipsFrame` para cada funcao.

O frame guarda:

- tamanho total da area local;
- offsets de parametros;
- offsets de variaveis locais;
- label unico de retorno da funcao.

### `emitText()`

Gera a secao `.text`.

O `main` e emitido primeiro. As demais funcoes sao emitidas depois.

Isso facilita a leitura do assembly gerado e combina com o ponto de entrada do MARS.

### `emitFunction(FunctionDefinitionNode function)`

Gera uma funcao inteira.

Fluxo:

1. seleciona o frame da funcao;
2. limpa escopos e loops ativos;
3. emite label da funcao;
4. emite prologo;
5. registra parametros no escopo inicial;
6. se for `main`, inicializa variaveis globais;
7. emite o corpo;
8. emite retorno default se necessario;
9. emite label de saida;
10. emite epilogo.

### `emitPrologue()`

Emite o prologo padrao da funcao:

```asm
addiu $sp, $sp, -FRAME_SIZE
sw $fp, 0($sp)
sw $ra, 4($sp)
move $fp, $sp
```

Isso cria o frame da funcao e salva `$fp` e `$ra`.

### `emitEpilogue(boolean isMain)`

Emite o fechamento da funcao:

```asm
move $sp, $fp
lw $fp, 0($sp)
lw $ra, 4($sp)
addiu $sp, $sp, FRAME_SIZE
```

Se for `main`, finaliza o programa:

```asm
li $v0, 10
syscall
```

Se for outra funcao, retorna ao chamador:

```asm
jr $ra
```

### `emitGlobalInitializers()`

Inicializa variaveis globais que possuem valor inicial.

Por simplicidade, os globais sao reservados em `.data` com zero e inicializados no inicio de `main`.

Exemplo C:

```c
int g = 3;
```

Ideia gerada:

```asm
li $t0, 3
sw $t0, g_g
```

Essa abordagem e simples e suficiente para o subconjunto do projeto.

### `emitBlock(BlockNode block)`

Gera um bloco `{ ... }`.

O metodo cria um novo escopo em `scopes`, percorre os itens do bloco e remove o escopo ao final.

Importante: esse escopo e apenas para resolver nomes durante a geracao. Ele nao cria um novo frame MIPS. O frame e por funcao.

### `emitDeclaration(DeclarationNode declaration)`

Gera declaracoes locais.

Se for uma lista de declaracoes, processa cada item.

Se for uma variavel local:

1. busca a localizacao da variavel no `currentFrame`;
2. registra essa localizacao no escopo atual;
3. se houver inicializador, gera a expressao e armazena no endereco da variavel.

### `emitStatement(StatementNode statement)`

Despacha statements:

- bloco;
- expression statement;
- `if`;
- `while`;
- `break`;
- `continue`;
- `return`.

Esse metodo e equivalente conceitual ao `executeStatement` do interpretador, mas emite MIPS em vez de executar.

### `emitIf(IfNode node)`

Gera labels para `if/else`.

Forma geral:

```asm
# condicao
beq $t0, $zero, else_label
# then
j endif_label
else_label:
# else
endif_label:
```

Mesmo sem `else`, o label `else_label` e usado como ponto de salto quando a condicao e falsa.

### `emitWhile(WhileNode node)`

Gera labels para `while`.

Forma geral:

```asm
while_start:
  # condicao
  beq $t0, $zero, while_end
  # corpo
  j while_start
while_end:
```

Tambem empilha um `MipsLoopContext`, usado por `break` e `continue`.

### `emitReturn(ReturnNode node)`

Gera a expressao de retorno, coloca o valor no registrador de retorno e salta para o label unico de saida da funcao.

Retornos usam:

- `$v0` para `int` e `char`;
- `$f0` para `float` e `double`;
- nenhum valor para `void`.

### `emitExpression(ExpressionNode node)`

Esse e o dispatcher principal de expressoes.

Ele reconhece o tipo concreto do no da AST e chama o metodo adequado.

Exemplos:

- `IntegerLiteralNode`: carrega constante com `li`;
- `FloatLiteralNode`: registra constante em `.data` e carrega com `l.s`;
- `VariableExpressionNode`: carrega da memoria;
- `AssignmentNode`: chama `emitAssignment`;
- `FunctionCallNode`: chama `emitFunctionCall`;
- `CastNode` e `ImplicitCastNode`: chamam `emitCast`;
- `TernaryNode`: chama `emitTernary`;
- `LogicalAndNode`: chama `emitLogicalAnd`;
- `LogicalOrNode`: chama `emitLogicalOr`;
- `BinaryOpNode`: chama `emitBinary`.

Convenção importante: expressoes que produzem valor deixam esse valor na pilha MIPS.

### `emitAssignment(AssignmentNode node)`

Gera atribuicao simples ou composta.

Para `=`:

1. gera o lado direito;
2. armazena no endereco do lado esquerdo.

Para `+=`, `-=`, `*=`, `/=`, `%=`:

1. carrega o valor atual do lado esquerdo;
2. gera o lado direito;
3. aplica a operacao;
4. armazena o resultado no lado esquerdo.

Ao final, a atribuicao tambem deixa o valor atribuido na pilha, porque em C atribuicao e expressao.

### `emitFunctionCall(FunctionCallNode node)`

Gera chamada de funcao.

Caso especial:

- se a funcao for `printf`, chama `emitPrintf`.

Para funcoes definidas pelo usuario:

1. gera cada argumento;
2. empilha os argumentos;
3. emite `jal nome_da_funcao`;
4. remove os argumentos da pilha;
5. empilha o valor retornado.

Structs por valor nao sao suportadas. Isso foi mantido simples de proposito.

### `emitPrintf(List<ExpressionNode> args)`

Implementa `printf` como built-in do compilador.

Nao existe chamada real para libc. O gerador quebra a string de formato em partes literais e formatos.

Suporte implementado:

- `%d` e `%i`: syscall 1;
- `%c`: syscall 11;
- `%s`: syscall 4;
- `%f`: syscall 2 para float e syscall 3 para double;
- `%%`: imprime `%`.

Exemplo:

```c
printf("x = %d\n", x);
```

Vira, conceitualmente:

```asm
la $a0, str_0
li $v0, 4
syscall

# valor de x
move $a0, $t0
li $v0, 1
syscall

la $a0, str_1
li $v0, 4
syscall
```

### `emitLiteralPrint(StringBuilder literal)`

Recebe um pedaco literal da string de formato e emite syscall de string.

Esse metodo usa `MipsStringTable` para garantir que o literal apareca em `.data`.

### `emitFormattedPrint(char spec, ExpressionNode arg)`

Emite o codigo para um argumento formatado de `printf`.

Ele primeiro gera a expressao do argumento e depois escolhe a syscall correta conforme o especificador.

### `emitCast(ExpressionNode source, TypeInfo target)`

Gera conversoes explicitas e implicitas.

O `SemanticChecker` ja inseriu `CastNode` e `ImplicitCastNode`, entao o back-end nao precisa decidir se a conversao e valida. Ele apenas emite a conversao correspondente.

### `castToInt`, `castToFloat`, `castToDouble`

Esses metodos fazem as conversoes usando instrucoes MIPS/FPU.

Exemplos:

```asm
mtc1 $t0, $f0
cvt.s.w $f0, $f0
```

converte inteiro para float.

```asm
cvt.w.s $f0, $f0
mfc1 $t0, $f0
```

converte float para inteiro.

### `emitTernary(TernaryNode node)`

Gera o operador `?:`.

Forma geral:

```asm
# condicao
beq $t0, $zero, false_label
# expressao verdadeira
j end_label
false_label:
# expressao falsa
end_label:
```

Somente o ramo escolhido e executado, como em C.

### `emitComma(CommaExpressionNode node)`

Gera o operador virgula.

Ele avalia todas as expressoes em ordem. Os valores intermediarios sao descartados. Apenas o ultimo valor permanece na pilha.

### `emitLogicalAnd(LogicalAndNode node)`

Gera `&&` com curto-circuito.

Se a esquerda for falsa, a direita nao e avaliada.

O resultado final e sempre `0` ou `1`.

### `emitLogicalOr(LogicalOrNode node)`

Gera `||` com curto-circuito.

Se a esquerda for verdadeira, a direita nao e avaliada.

O resultado final e sempre `0` ou `1`.

### `emitIncrement(UnaryExpressionNode node)`

Gera:

- `++x`;
- `--x`;
- `x++`;
- `x--`.

Para pos-fixado, o valor produzido e o antigo.

Para pre-fixado, o valor produzido e o novo.

O metodo usa:

- `duplicateTopValue`;
- `addImmediateToTop`;
- `storeStackValueToLValue`.

### `emitUnaryMinus(TypeInfo type)`

Gera negacao unaria.

Para inteiro:

```asm
sub $t0, $zero, $t0
```

Para float/double:

```asm
neg.s
neg.d
```

### `emitBinary(BinaryOpNode node)`

Despacha operadores binarios:

- `+`;
- `-`;
- `*`;
- `/`;
- `%`;
- `<`;
- `>`;
- `<=`;
- `>=`;
- `==`;
- `!=`.

Ele gera esquerda e direita, depois chama:

- `emitArithmetic`, para aritmetica;
- `emitComparison`, para comparacoes.

### `emitArithmetic(String op, TypeInfo type)`

Gera operacoes aritmeticas.

Para inteiros:

- `add`;
- `sub`;
- `mul`;
- `div` + `mflo`;
- `div` + `mfhi` para `%`.

Para float:

- `add.s`;
- `sub.s`;
- `mul.s`;
- `div.s`.

Para double:

- `add.d`;
- `sub.d`;
- `mul.d`;
- `div.d`.

### `emitComparison(String op, TypeInfo operandType)`

Gera comparacoes.

Para inteiros, usa pseudo-instrucoes simples do MARS:

- `slt`;
- `sgt`;
- `sle`;
- `sge`;
- `seq`;
- `sne`.

Para float/double, chama `emitFloatComparison`.

### `emitFloatComparison(String op, boolean isDouble)`

Gera comparacoes de ponto flutuante.

Usa instrucoes como:

```asm
c.lt.s
c.le.s
c.eq.s
c.lt.d
c.le.d
c.eq.d
bc1t
bc1f
```

O resultado final e convertido para inteiro `0` ou `1`, porque condicoes no restante do compilador usam inteiros.

### `emitAddress(ExpressionNode node)`

Calcula o endereco de um lvalue.

Casos suportados:

- variavel simples;
- campo de struct.

Para campo de struct, calcula:

```text
endereco base + offset do campo
```

O endereco final fica em `$t9`.

### `emitLocationAddress(MipsLocation location)`

Transforma uma localizacao em endereco MIPS.

Para global:

```asm
la $t9, g_x
```

Para local/parametro:

```asm
addiu $t9, $fp, offset
```

### `emitLoadLocation` e `emitLoadFromAddress`

Carregam um valor da memoria e empilham o resultado.

Usam:

- `lw` para int/char;
- `l.s` para float;
- `lwc1` duas vezes para double.

O double usa duas instrucoes de word em vez de `l.d` para evitar erro de alinhamento no MARS quando a pilha nao esta alinhada em 8 bytes.

### `storeStackValueToLValue` e `storeStackValueToLocation`

Armazenam o valor do topo da pilha em um endereco.

A diferenca:

- `storeStackValueToLValue` recebe uma expressao atribuivel;
- `storeStackValueToLocation` recebe uma localizacao ja calculada.

Ambos sabem armazenar int/char, float e double.

### `duplicateTopValue(TypeInfo type)`

Duplica o valor no topo da pilha.

Usado principalmente para incremento/decremento, onde e preciso preservar valor antigo ou novo.

### `addImmediateToTop(TypeInfo type, int delta)`

Soma `+1` ou `-1` ao valor do topo da pilha.

Usado por `++` e `--`.

Funciona para:

- int/char;
- float;
- double.

### `lookup(String name)`

Resolve o nome de uma variavel.

Ordem:

1. escopos locais ativos;
2. globais.

Retorna um `MipsLocation`.

### `pushInt`, `popInt`, `pushFloat`, `popFloat`, `pushDouble`, `popDouble`

Implementam a pilha de temporarios em MIPS.

Essa e a parte mais parecida com o exemplo MiniLang.

Exemplo:

```asm
addiu $sp, $sp, -4
sw $t0, 0($sp)
```

empilha um inteiro.

```asm
lw $t0, 0($sp)
addiu $sp, $sp, 4
```

desempilha um inteiro.

### `discardStackValue(TypeInfo type)`

Remove da pilha um valor que nao sera usado.

Usado em:

- expression statements;
- operador virgula;
- cast para `void`;
- valores intermediarios.

### `popReturnValue(TypeInfo type)` e `pushReturnValue(TypeInfo type)`

Fazem a ponte entre a pilha de temporarios e a convencao de retorno.

Retorno:

- int/char em `$v0`;
- float/double em `$f0`.

### `popAsBoolean(TypeInfo type, String targetReg)`

Converte um valor para booleano `0` ou `1`.

Usado em:

- `if`;
- `while`;
- `!`;
- `&&`;
- `||`;
- ternario.

Para int/char, compara com zero.

Para float/double, compara com zero usando FPU.

### `parseInteger`, `parseChar`, `unescapeString`

Funcoes auxiliares copiadas conceitualmente do interpretador.

Elas transformam literais da AST em valores utilizaveis na geracao.

## `MipsEmitter.java`

Classe pequena responsavel por acumular o texto do assembly.

Ela separa:

- secao `.data`;
- secao `.text`.

### `data(String line)`

Adiciona uma linha na secao `.data`.

### `text(String line)`

Adiciona uma linha na secao `.text`.

### `label(String label)`

Emite um label:

```asm
label:
```

### `newLabel(String prefix)`

Gera labels unicos.

Exemplo:

```text
L_while_start_0
L_while_end_1
```

Isso evita colisao entre varios `if` e `while`.

### `build()`

Monta o assembly final:

```asm
.data
...

.text
.globl main
...
```

### `escapeString(String value)`

Escapa strings para uso em `.asciiz`.

Converte, por exemplo:

- newline para `\n`;
- tab para `\t`;
- aspas para `\"`;
- barra para `\\`.

## `MipsStringTable.java`

Gerencia constantes emitidas em `.data`.

Atualmente registra:

- strings;
- literais float.

### `stringLabel(String value)`

Retorna o label de uma string.

Se a string ainda nao existe, cria um novo label:

```asm
str_0: .asciiz "Hi\n"
```

Se ja existe, reutiliza o mesmo label.

### `floatLabel(String value)`

Retorna o label de um literal float.

Exemplo:

```asm
.align 2
flt_0: .float .5
```

Literals double diretos nao existem na gramatica atual; doubles aparecem por conversao ou variaveis.

## `MipsLayout.java`

Responsavel por calcular tamanhos e offsets.

Isso e necessario porque, em MIPS, variaveis e campos precisam virar enderecos concretos.

### `registerStruct(StructDeclarationNode node)`

Registra o layout de uma struct.

Exemplo:

```c
struct Point {
    int x;
    float y;
};
```

gera conceitualmente:

```text
x -> offset 0
y -> offset 4
size -> 8
```

### `sizeOf(TypeInfo type)`

Retorna o tamanho do tipo.

Decisoes adotadas:

```text
char   -> 4 bytes
int    -> 4 bytes
float  -> 4 bytes
double -> 8 bytes
struct -> soma alinhada dos campos
```

`char` usa 4 bytes de proposito. Isso simplifica o projeto e evita misturar `lb/sb` com `lw/sw`.

### `alignmentOf(TypeInfo type)`

Retorna alinhamento:

- double: 8;
- demais tipos: 4;
- struct: maior alinhamento dos campos.

### `fieldOffset(TypeInfo structType, String fieldName)`

Retorna o offset de um campo dentro da struct.

Usado por `emitAddress` para gerar acesso como:

```c
p.x
```

### `align(int value, int alignment)`

Arredonda um valor para o proximo multiplo do alinhamento.

Usado em structs e frames.

## `MipsFrame.java`

Representa o frame de ativacao de uma funcao.

Cada chamada de funcao tem um frame.

O frame guarda:

- espaco para `$fp` salvo;
- espaco para `$ra` salvo;
- variaveis locais;
- parametros;
- label de retorno.

### Constantes

```java
SAVED_FP_OFFSET = 0
SAVED_RA_OFFSET = 4
FIRST_LOCAL_OFFSET = 8
```

Dentro do frame:

```text
0($fp)  -> fp antigo
4($fp)  -> ra antigo
8($fp)  -> primeira variavel local
```

### `build(FunctionDefinitionNode function, MipsLayout layout, MipsEmitter emitter)`

Cria o frame de uma funcao.

Fluxo:

1. percorre o corpo da funcao;
2. coleta variaveis locais;
3. calcula offsets;
4. calcula tamanho total do frame;
5. calcula offsets dos parametros;
6. cria label unico de retorno.

### `savedFpOffset()` e `savedRaOffset()`

Retornam os offsets fixos usados pelo prologo e epilogo.

### `ensurePassable(TypeInfo type, String what)`

Bloqueia passagem de struct por valor.

Isso mantem a entrega simples. O projeto suporta campos de struct, mas nao implementa copia completa de struct como argumento de funcao.

### `LocalAllocator`

Classe interna que percorre statements e declaracoes para encontrar variaveis locais.

Ela visita:

- blocos;
- listas de declaracao;
- declaracoes de variavel;
- ramos de `if`;
- corpo de `while`.

O objetivo e descobrir todo espaco local necessario antes de emitir o codigo da funcao.

## `MipsLocation.java`

Representa onde uma variavel esta no MIPS.

Existem dois tipos:

```java
GLOBAL
FRAME
```

### Global

Criado com:

```java
MipsLocation.global(name, type, label)
```

Representa variavel em `.data`.

Exemplo:

```asm
g_x: .word 0
```

### Frame

Criado com:

```java
MipsLocation.frame(name, type, offset)
```

Representa variavel local ou parametro acessado via `$fp`.

Exemplo:

```asm
addiu $t9, $fp, 8
```

## `MipsLoopContext.java`

Classe simples para guardar labels de loop.

Campos:

```java
continueLabel
breakLabel
```

Quando o gerador entra em um `while`, ele empilha um `MipsLoopContext`.

Quando encontra:

```c
continue;
```

gera salto para `continueLabel`.

Quando encontra:

```c
break;
```

gera salto para `breakLabel`.

## Como Variaveis Sao Representadas

No interpretador, uma variavel era um nome dentro de `Memory`.

No MIPS, uma variavel precisa virar endereco.

### Variavel Global

Exemplo:

```c
int g;
```

vira:

```asm
g_g: .word 0
```

Uso:

```asm
la $t9, g_g
lw $t0, 0($t9)
```

### Variavel Local

Exemplo:

```c
int x;
```

vira um offset no frame:

```text
x -> 8($fp)
```

Uso:

```asm
addiu $t9, $fp, 8
lw $t0, 0($t9)
```

### Parametro

Parametros sao empilhados pelo chamador antes do `jal`.

A funcao chamada acessa esses parametros por offsets calculados no frame.

### Campo De Struct

Exemplo:

```c
p.x
```

vira:

```text
endereco de p + offset de x
```

## Como Expressoes Sao Geradas

O projeto usa a pilha real do MIPS como pilha de temporarios.

Isso segue o exemplo MiniLang:

1. gera esquerda;
2. empilha resultado;
3. gera direita;
4. empilha resultado;
5. desempilha direita;
6. desempilha esquerda;
7. emite operacao;
8. empilha resultado.

Exemplo C:

```c
a + b
```

Forma conceitual:

```asm
# carrega a
push
# carrega b
push
pop $t1
pop $t0
add $t0, $t0, $t1
push $t0
```

Isso nao e o MIPS mais otimizado possivel, mas e simples, correto e facil de explicar.

## Como Funcoes Sao Geradas

Cada funcao vira um label MIPS.

Exemplo:

```c
int add(int a, int b) {
    return a + b;
}
```

vira conceitualmente:

```asm
add:
  prologo
  # corpo
  # return em $v0
  j L_add_return
L_add_return:
  epilogo
```

Chamadas usam:

```asm
jal add
```

O valor retornado fica em:

- `$v0` para inteiro/char;
- `$f0` para float/double.

## Como `printf` Funciona

`printf` nao e chamada real de biblioteca C.

Ela e uma funcao externa tratada pelo compilador.

O gerador le a string de formato e converte para syscalls MARS.

Exemplo:

```c
printf("%d\n", x);
```

vira:

```asm
# imprime x como inteiro
li $v0, 1
syscall

# imprime newline como string literal
li $v0, 4
syscall
```

Isso e suficiente para os exemplos e mantem a entrega simples.

## Testes Da Entrega 07

Os testes ficam em:

```text
in/mips/
```

As saidas esperadas ficam em:

```text
out_expected/mips/
```

Casos cobertos:

- hello world com `printf`;
- aritmetica inteira;
- precedencia com `*`, `/`, `%`;
- `if`;
- `while`;
- `break`;
- `continue`;
- chamada de funcao;
- casts;
- `char`;
- `float`;
- `double`;
- struct simples;
- variavel global.

Comando principal:

```bash
make clean && make test-mips
```

Validacao completa usada:

```bash
make clean && make run && make dot && make test-exec && make test-mips
```

## Limites Mantidos De Proposito

Esta entrega nao tenta implementar C completo.

Nao foram adicionados:

- ponteiros;
- arrays;
- heap;
- `scanf`;
- `for`;
- `switch`;
- ABI C completa;
- passagem de struct por valor;
- biblioteca C real.

Essas ausencias sao intencionais. O objetivo e finalizar o compilador para o subconjunto que o front-end ja aceita, sem inventar uma linguagem maior.

## Por Que A Implementacao Continua Simples

A implementacao segue uma linha direta:

```text
AST tipada -> caminhamento -> emitter MIPS
```

Nao ha:

- otimizador;
- alocador de registradores;
- IR extra complexa;
- multiplas passadas sofisticadas;
- dependencia de biblioteca externa alem do MARS para executar.

A unica parte naturalmente maior e o suporte a `float` e `double`, porque MIPS usa FPU e instrucoes diferentes. Mesmo assim, essa complexidade ficou concentrada em poucos metodos:

- `emitArithmetic`;
- `emitComparison`;
- `emitFloatComparison`;
- `emitCast`;
- `pushFloat`/`popFloat`;
- `pushDouble`/`popDouble`.

## Como Esta Sendo Feito Atualmente E Como A Entrega 07 Interfere

Atualmente, o compilador sempre passa pelo mesmo front-end (`lexer -> parser -> SemanticChecker -> AST tipada`); a Entrega 07 interfere apenas depois da AST pronta, adicionando a opcao `--mips`, que percorre essa AST e gera assembly MIPS sem alterar o funcionamento antigo de `--ast` e `--run`.
