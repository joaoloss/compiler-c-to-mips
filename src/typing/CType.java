package typing;
// Enumeração dos tipos primitivos do subconjunto de C reconhecido pela gramática.

import parser.CLexer;

public enum CType {
	INT_TYPE,
    FLOAT_TYPE,
	DOUBLE_TYPE,
	CHAR_TYPE,
	STRUCT_TYPE,
	VOID_TYPE,
	STRING_TYPE;

	// Ponte entre análise sintática e análise semântica.
    public static CType getType(int lexerTokenType)
    {
		switch(lexerTokenType) {
			case CLexer.INT:	return INT_TYPE;
			case CLexer.FLOAT: 	return FLOAT_TYPE;
			case CLexer.DOUBLE: return DOUBLE_TYPE;
			case CLexer.CHAR:   return CHAR_TYPE;
			case CLexer.STRUCT: return STRUCT_TYPE;
			case CLexer.VOID:   return VOID_TYPE;
		}
        return null;
    }

	// Define o conjunto de tipos que entram nas regras aritméticas de C.
	public boolean isArithmetic() {
		return this == CHAR_TYPE || this == INT_TYPE || this == FLOAT_TYPE || this == DOUBLE_TYPE;
	}

	// Define os tipos aceitos pelo operador de resto (%).
	public boolean isInteger() {
		return this == CHAR_TYPE || this == INT_TYPE;
	}

	// Implementa a promoção inteira usada antes de operadores aritméticos.
	public CType promoteInteger() {
		return this == CHAR_TYPE ? INT_TYPE : this;
	}

	// Implementa a "usual arithmetic conversion" simplificada.
	public CType usualArithmeticConversion(CType that) {
		if (that == null || !this.isArithmetic() || !that.isArithmetic()) {
			return null;
		}
		CType left = this.promoteInteger();
		CType right = that.promoteInteger();
		if (left == DOUBLE_TYPE || right == DOUBLE_TYPE) return DOUBLE_TYPE;
		if (left == FLOAT_TYPE || right == FLOAT_TYPE) return FLOAT_TYPE;
		return INT_TYPE;
	}

	// Forma textual do tipo usada nas mensagens de erro e na tabela de símbolos.
	public String toString() {
		switch(this) {
			case INT_TYPE:	return "int";
			case FLOAT_TYPE: return "float";
			case DOUBLE_TYPE: return "double";
			case CHAR_TYPE: return "char";
			case STRUCT_TYPE: return "struct";
			case VOID_TYPE: return "void";
			case STRING_TYPE: return "string";
		}
        return null;
	}
}
