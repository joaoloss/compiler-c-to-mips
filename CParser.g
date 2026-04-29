parser grammar CParser;

options {
  tokenVocab=CLexer;
}

// Ponto de entrada — o arquivo inteiro
program:
    translation_unit EOF
    ;

// Sequência de declarações e funções no nível global
// ex: int x;  void f() {}  int g() {}
translation_unit:
    // MUDEI
    // external_declaration
    // | translation_unit external_declaration
    external_declaration+
    ;

// Um item global: função ou declaração de variável/tipo
// ex: int x = 0;   int f() {}
external_declaration:
    function_definition
    | declaration
    ;

// Definição completa de função: tipo + nome + parâmetros + corpo
// ex: int soma(int a, int b) { return a + b; }
function_definition:
    declaration_specifiers declarator compound_statement
    ;

// Expressão mais simples: literal, identificador ou expressão entre parênteses
// ex: x   42   "ola"   (x + 1)
primary_expression:
    IDENTIFIER
    | CONSTANT
    | STRING_LITERAL
    | '(' expression ')'
    ;

// Expressão com operação aplicada APÓS o operando
// ex: x++   x--   f(a, b)   p.campo
postfix_expression:
  primary_expression
  | postfix_expression DOT IDENTIFIER
  | postfix_expression L_PAREN argument_expression_list? R_PAREN
  | postfix_expression INCREMENT
  | postfix_expression DECREMENT
  ;

// Lista de argumentos passados em uma chamada de função
// ex: f(a, b, c)  →  a, b, c
argument_expression_list:
  assignment_expression (COMMA assignment_expression)*
  ;

// Expressão com operação aplicada ANTES do operando
// ex: ++x   --x   -x   !x
unary_expression:
  postfix_expression
  | INCREMENT unary_expression
  | DECREMENT unary_expression
  | unary_operator cast_expression
  ;

// Operadores unários válidos: negação lógica, positivo, negativo
// ex: !x   +x   -x
unary_operator:
  EXCLAMATION
  | PLUS
  | MINUS
  ;


// Conversão explícita de tipo (cast), ou expressão simples sem cast
// ex: (int)x   (float)y   x
cast_expression:
  unary_expression
  | L_PAREN type_name R_PAREN cast_expression
  ;

// Expressão com *, / ou %
// ex: a * b   x / y   n % 2
multiplicative_expression:
  // MUDEI
  // cast_expression
  // | multiplicative_expression MULTIPLY cast_expression
  // | multiplicative_expression DIV cast_expression
  // | multiplicative_expression MOD cast_expression
  cast_expression ((MULTIPLY | DIV | MOD) cast_expression)*
  ;

// Expressão com + ou -
// ex: a + b   x - 1
additive_expression:
  // MUDEI
  // multiplicative_expression
  // | additive_expression PLUS multiplicative_expression
  // | additive_expression MINUS multiplicative_expression
  multiplicative_expression ((PLUS | MINUS) multiplicative_expression)*
  ;

// Comparação de ordem: <, >, <=, >=
// ex: x > 0   a <= b
relational_expression:
  // MUDEI
  // additive_expression
  // | relational_expression LT additive_expression
  // | relational_expression GT additive_expression
  // | relational_expression LE additive_expression
  // | relational_expression GE additive_expression
  additive_expression ((LT | GT | LE | GE) additive_expression)*
  ;

// Comparação de igualdade: == ou !=
// ex: x == 0   a != b
equality_expression:
  // MUDEI
  // relational_expression
  // | equality_expression EQ relational_expression
  // | equality_expression NE relational_expression
  relational_expression ((EQ | NE) relational_expression)*
  ;

// E lógico: verdadeiro somente se AMBOS os lados forem verdadeiros
// ex: x > 0 && x < 10
logical_AND_expression:
  // MUDEI
  // equality_expression
  // | logical_AND_expression AND equality_expression
  equality_expression (AND equality_expression)*
  ;

// OU lógico: verdadeiro se PELO MENOS UM lado for verdadeiro
// ex: x == 0 || x == 1
logical_OR_expression:
  // MUDEI
  // logical_AND_expression
  // | logical_OR_expression OR logical_AND_expression
  logical_AND_expression (OR logical_AND_expression)*
  ;

// Operador ternário: condição ? valor_true : valor_false
// ex: x > 0 ? x : -x
conditional_expression:
  logical_OR_expression
  | logical_OR_expression QUESTION expression COLON conditional_expression
  ;

// Atribuição simples ou composta, ou expressão sem atribuição
// ex: x = 5   x += 2   x *= 3   x + 1
assignment_expression:
  conditional_expression
  | unary_expression assignment_operator assignment_expression
  ;

// Operadores de atribuição válidos
// ex: =   *=   /=   %=   +=   -=
assignment_operator:
  ASSIGN
  | MUL_ASSIGN
  | DIV_ASSIGN
  | MOD_ASSIGN
  | ADD_ASSIGN
  | SUB_ASSIGN
  ;

// Expressão genérica, incluindo uso do operador vírgula
// ex: x = 1   a + b   x++, y++
expression:
  // MUDEI
  // assignment_expression
  // | expression COMMA assignment_expression
  assignment_expression (COMMA assignment_expression)*
  ;

// Expressão cujo valor é conhecido em tempo de compilação
// ex: 10 + 2   sizeof(int)
constant_expression:
  conditional_expression
  ;

// Declaração de variável ou tipo, terminada em ponto e vírgula
// ex: int x;   int x = 0, y = 1;   typedef int Inteiro;
declaration:
  declaration_specifiers init_declarator_list? SEMICOLON
  ;

// Um ou mais especificadores antes do nome da variável
// ex: int   typedef int   struct Ponto
declaration_specifiers:
  // MUDEI
  // type_specifier
  // | type_specifier declaration_specifiers
  type_specifier+
  ;

// Lista de variáveis declaradas juntas
// ex: int a, b = 0, c;  →  a, b = 0, c
init_declarator_list:
  // MUDEI
  // init_declarator
  // | init_declarator_list COMMA init_declarator
  init_declarator (COMMA init_declarator)*
  ;

// Um declarador com ou sem valor inicial
// ex: x   x = 10
init_declarator:
  declarator
  | declarator ASSIGN initializer
  ;

// Tipo primitivo ou struct
// ex: int   float   char   bool   void   struct Ponto
type_specifier:
  VOID
  | CHAR
  | INT
  | FLOAT
  | DOUBLE
  | BOOL
  | struct_specifier
  ;

// Declaração de struct com corpo ou referência pelo nome
// ex: struct { int x; float y; }   struct Ponto
struct_specifier:
  STRUCT IDENTIFIER? L_BRACE struct_declaration_list R_BRACE
  | STRUCT IDENTIFIER
  ;

// Sequência de campos dentro de um struct
// ex: int x;  float y;
struct_declaration_list:
  // MUDEI
  // struct_declaration
  // | struct_declaration_list struct_declaration
  struct_declaration+
  ;

// Uma linha de campos dentro de um struct (mesmo tipo, vários nomes)
// ex: int x, y;   float z;
struct_declaration:
  specifier_qualifier_list struct_declarator_list? SEMICOLON
  ;

// Tipo de um campo dentro de struct
// ex: int   float   struct S
specifier_qualifier_list:
  // MUDEI
  // type_specifier
  // | type_specifier specifier_qualifier_list
  type_specifier+
  ;

// Lista de nomes de campos do mesmo tipo dentro do struct
// ex: int x, y;  →  x, y
struct_declarator_list:
  // MUDEI
  // struct_declarator
  // | struct_declarator_list COMMA struct_declarator
  struct_declarator (COMMA struct_declarator)*
  ;

// Um único campo do struct
// ex: x   y   z
struct_declarator:
  declarator
  ;

// Nome de variável, função ou agrupamento com parênteses
// ex: x   f(int a)   (x)
declarator:
  direct_declarator
  ;

// Nome propriamente dito: identificador simples ou função com parâmetros
// ex: x   f(int a, int b)   (declarator)
direct_declarator:
  IDENTIFIER
  | L_PAREN declarator R_PAREN
  | direct_declarator L_PAREN parameter_list? R_PAREN
  ;

// Lista de parâmetros de uma função
// ex: int a, float b
parameter_list:
  // MUDEI
  // parameter_declaration
  // | parameter_list COMMA parameter_declaration
  parameter_declaration (COMMA parameter_declaration)*
  ;

// Um parâmetro: tipo + nome, ou só tipo (em protótipos)
// ex: int a   float   void
parameter_declaration:
  declaration_specifiers declarator
  | declaration_specifiers
  ;

// Um tipo sem nome de variável — usado em casts e protótipos
// ex: (int)   (float)   struct Ponto
type_name:
  specifier_qualifier_list
  ;

// Valor inicial de uma variável: expressão simples
// ex: = 5
initializer:
  assignment_expression
  ;

// Qualquer tipo de instrução executável
// ex: { }   x = 1;   if (x) {}   while (x) {}   return x;
statement:
  compound_statement
  | expression_statement
  | selection_statement
  | iteration_statement
  | jump_statement
  ;

// Bloco de instruções entre chaves
// ex: { int x = 0; return x; }
compound_statement:
  L_BRACE block_item_list? R_BRACE
  ;

// Sequência de itens dentro de um bloco
// ex: int x; x = 1; return x;
block_item_list:
  // MUDEI
  // block_item
  // | block_item_list block_item
  block_item+
  ;

// Um item dentro de um bloco: declaração local ou instrução
// ex: int x = 0;   x++;   return 0;
block_item:
  declaration
  | statement
  ;

// Expressão seguida de ponto e vírgula, ou instrução vazia (só ;)
// ex: x++;   f(a);   ;
expression_statement:
  expression? SEMICOLON
  ;

// Instrução condicional if, com ou sem else
// ex: if (x > 0) { } else { }
selection_statement:
  IF L_PAREN expression R_PAREN statement
  | IF L_PAREN expression R_PAREN statement ELSE statement
  ;

// Laço while
// ex: while (x > 0) { x--; }
iteration_statement:
  WHILE L_PAREN expression R_PAREN statement
  ;

// Desvio de fluxo: sair do laço, pular iteração ou retornar valor
// ex: break;   continue;   return x;   return;
jump_statement:
  CONTINUE SEMICOLON
  | BREAK SEMICOLON
  | RETURN expression? SEMICOLON
  ;
