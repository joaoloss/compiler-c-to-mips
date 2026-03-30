lexer grammar c_grammar;

WS : [ \t\n]+ -> skip ;

fragment DIGIT : [0-9] ;
fragment NON_ZERO_DIGIT : [1-9] ;
fragment LETTER : [a-zA-Z] ;
fragment NON_DIGIT : (LETTER | '_') ; 
fragment HEX_PREFIX : '0' [xX] ;
fragment HEX_DIGIT : [0-9a-fA-F] ;
fragment SIMPLE_ESCAPE_SEQ : '\\' ['\\"abfnrtv] ;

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

INT_CONSTANT: NON_ZERO_DIGIT DIGIT*;
HEX_CONSTANT: HEX_PREFIX HEX_DIGIT+ ;

FLOAT_CONSTANT: (DIGIT* '.' DIGIT+ | DIGIT+ '.') ;
HEX_FLOAT_CONSTANT: HEX_PREFIX (HEX_DIGIT* '.' HEX_DIGIT+ | HEX_DIGIT+ '.' ) ;

CHAR_CONSTANT: '\'' ( ~['\\] | SIMPLE_ESCAPE_SEQ ) '\'' ;