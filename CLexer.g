lexer grammar CLexer;

@header {
  package parser;
}

WS : [ \t\n]+ -> skip ;

fragment DIGIT : [0-9] ;
fragment NON_ZERO_DIGIT : [1-9] ;
fragment HEX_DIGIT : [0-9a-fA-F] ;
fragment OCTAL_DIGIT : [0-7] ;
fragment NON_DIGIT : (LETTER | '_') ; 
fragment HEX_PREFIX : '0' [xX] ;
fragment CHAR_HEX_ESCAPE_SEQUENCE: '\\' 'x' HEX_DIGIT+ ;
fragment LETTER : [a-zA-Z] ;
fragment SIMPLE_ESCAPE_SEQ : '\\' ('\\'|'\''|'"'|'a'|'b'|'f'|'n'|'r'|'t'|'v') ;
fragment S_CHAR: (~('\''|'\\'|'\n'|'"') | SIMPLE_ESCAPE_SEQ | '\\' '\n' ) ;
// Nota: '\n' = escape de nova linha (barra + 'n')
// '\' + newline = continuação de linha (remove a quebra real)
// ex: "a\nb" vs "a\
// b"
// Portanto, "SIMPLE_ESCAPE_SEQ | '\\' '\n'" em S_CHAR não é uma redundância.

BOOL: 'bool' ;
BREAK: 'break' ;
CHAR: 'char' ;
CONTINUE: 'continue' ;
DOUBLE: 'double' ;
ELSE: 'else' ;
FALSE: 'false' ;
FLOAT: 'float' ;
IF: 'if' ;

INT: 'int' ;
RETURN: 'return' ;
SIZEOF: 'sizeof' ;

STRUCT: 'struct' ;
TRUE: 'true' ;
TYPEDEF: 'typedef' ;
TYPEOF: 'typeof' ;
VOID: 'void' ;

WHILE: 'while' ;

IDENTIFIER: NON_DIGIT (NON_DIGIT | DIGIT)* ;

CONSTANT: INTEGER_CONSTANT | FLOAT_CONSTANT | CHAR_CONSTANT ;

DECIMAL_CONSTANT: NON_ZERO_DIGIT DIGIT* ;
HEX_CONSTANT: HEX_PREFIX HEX_DIGIT+ ;
OCTAL_CONSTANT: '0' OCTAL_DIGIT* ;

INTEGER_CONSTANT: DECIMAL_CONSTANT | HEX_CONSTANT | OCTAL_CONSTANT ;
FLOAT_CONSTANT: (DIGIT* '.' DIGIT+ | DIGIT+ '.') ;
CHAR_CONSTANT: '\'' ( ~('\''|'\\') | SIMPLE_ESCAPE_SEQ | CHAR_HEX_ESCAPE_SEQUENCE ) '\'' ; 

STRING_LITERAL: '"' S_CHAR* '"' ;

L_PAREN: '(' ;
R_PAREN: ')' ;
L_BRACE: '{' ;
R_BRACE: '}' ;
L_BRACK: '[' ;
R_BRACK: ']' ;
DOT: '.' ;

INCREMENT: '++' ;
DECREMENT: '--' ;
MULTIPLY: '*' ;
PLUS: '+' ;
MINUS: '-' ;
TILDE: '~' ;
EXCLAMATION: '!' ;

DIV: '/' ;
MOD: '%' ;
LT: '<' ;
GT: '>' ;
LE: '<=' ;
GE: '>=' ;
EQ: '==' ;
NE: '!=' ;
AND: '&&' ;
OR: '||' ;

QUESTION: '?' ;
COLON: ':' ;
SEMICOLON: ';' ;
COMMA: ',' ;

ASSIGN: '=' ;
MUL_ASSIGN: '*=' ;
DIV_ASSIGN: '/=' ;
MOD_ASSIGN: '%=' ;
ADD_ASSIGN: '+=' ;
SUB_ASSIGN: '-=' ;

COMMENT_LINE: '//' ~[\n\r]* -> skip  ;
COMMENT_BLOCK: '/*' .*? '*/' -> skip ;

UNKNOWN: . ;