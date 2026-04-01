lexer grammar c_grammar;

WS : [ \t\n]+ -> skip ;

fragment DIGIT : [0-9] ;
fragment NON_ZERO_DIGIT : [1-9] ;
fragment LETTER : [a-zA-Z] ;
fragment NON_DIGIT : (LETTER | '_') ; 
fragment HEX_PREFIX : '0' [xX] ;
fragment HEX_DIGIT : [0-9a-fA-F] ;
fragment SIMPLE_ESCAPE_SEQ : '\\' ('\\'|'\''|'"'|'a'|'b'|'f'|'n'|'r'|'t'|'v') ;
fragment CHAR_HEX_ESCAPE_SEQUENCE: '\\' 'x' HEX_DIGIT+ ;
fragment S_CHAR: (~('\''|'\\'|'\n'|'"') | SIMPLE_ESCAPE_SEQ );
fragment CHARACTER_SEQUENCE: S_CHAR* ;

BOOL: 'bool' ;
BREAK: 'break' ;
CASE: 'case' ;
CHAR: 'char' ;
CONST: 'const' ;
CONTINUE: 'continue' ;
DEFAULT: 'default' ;
DOUBLE: 'double' ;
ELSE: 'else' ;
FALSE: 'false' ;
FLOAT: 'float' ;
IF: 'if' ;

INT: 'int' ;
LONG: 'long' ;
RETURN: 'return' ;
SHORT: 'short' ;
SIGNED: 'signed' ;
SIZEOF: 'sizeof' ;
STATIC: 'static' ;

STRUCT: 'struct' ;
TRUE: 'true' ;
TYPEDEF: 'typedef' ;
TYPEOF: 'typeof' ;
UNSIGNED: 'unsigned' ;
VOID: 'void' ;

WHILE: 'while' ;

IDENFIFIER: NON_DIGIT (NON_DIGIT | DIGIT)* ;

INT_CONSTANT: '0' | (NON_ZERO_DIGIT DIGIT*) ; // Ver como tratar quando é zero (0000, 0001, etc)
HEX_CONSTANT: HEX_PREFIX HEX_DIGIT+ ;

FLOAT_CONSTANT: (DIGIT* '.' DIGIT+ | DIGIT+ '.') ;
HEX_FLOAT_CONSTANT: HEX_PREFIX (HEX_DIGIT* '.' HEX_DIGIT+ | HEX_DIGIT+ '.' ) ;

CHAR_CONSTANT: '\'' ( ~('\''|'\\') | SIMPLE_ESCAPE_SEQ | CHAR_HEX_ESCAPE_SEQUENCE ) '\'' ;

STRING_LITERAL: '"' CHARACTER_SEQUENCE '"' ;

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

COMMENT_LINE: '//' ~[\n]* ;
COMMENT_BLOCK: '/*' .*? '*/' ;
