parser grammar CParser;

options {
  tokenVocab=CLexer;
}

primary_expression:
    IDENTIFIER
    | CONSTANT
    | STRING_LITERAL
    | '(' expression ')'
    ;

