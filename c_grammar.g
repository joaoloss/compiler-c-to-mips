lexer grammar c_grammar;

WS : [ \t\n]+ -> skip ;

fragment DIGIT : [0-9] ;
fragment LETTER : [a-zA-Z] ;
fragment NON_DIGIT : (LETTER | '_') ; 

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