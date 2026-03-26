lexer grammar c_grammar;

WS : [ \t\n]+ -> skip ;

fragment DIGIT : [0-9] ;
fragment LETTER : [a-zA-Z] ;

ALIGNAS: 'alignas' ;
ALIGNOF: 'alignof' ;
AUTO: 'auto' ;
BOOL: 'bool' ;
BREAK: 'break' ;
CASE: 'case' ;
CHAR: 'char' ;
CONST: 'const' ;
CONSTEXPR: 'constexpr' ;
CONTINUE: 'continue' ;
DEFAULT: 'default' ;
DO: 'do' ;
DOUBLE: 'double' ;
ELSE: 'else' ;
ENUM: 'enum' ;
EXTERN: 'extern' ;
FALSE: 'false' ;
FLOAT: 'float' ;
FOR: 'for' ;
GOTO: 'goto' ;
IF: 'if' ;
INLINE: 'inline' ;

INT: 'int' ;
LONG: 'long' ;
NULLPTR: 'nullptr' ;
REGISTER: 'register' ;
RESTRICT: 'restrict' ;
RETURN: 'return' ;
SHORT: 'short' ;
SIGNED: 'signed' ;
SIZEOF: 'sizeof' ;
STATIC: 'static' ;
STATIC_ASSERT: 'static_assert' ;

STRUCT: 'struct' ;
SWITCH: 'switch' ;
THREAD_LOCAL: 'thread_local' ;
TRUE: 'true' ;
TYPEDEF: 'typedef' ;
TYPEOF: 'typeof' ;
TYPEOF_UNQUAL: 'typeof_unqual' ;
UNION: 'union' ;
UNSIGNED: 'unsigned' ;
VOID: 'void' ;
VOLATILE: 'volatile' ;

WHILE: 'while' ;
Atomic: '_Atomic' ;
BitInt: '_BitInt' ;
Complex: '_Complex' ;
Decimal128: '_Decimal128' ;
Decimal32: '_Decimal32' ;
Decimal64: '_Decimal64' ;
Generic: '_Generic' ;
Imaginary: '_Imaginary' ;
Noreturn: '_Noreturn' ;