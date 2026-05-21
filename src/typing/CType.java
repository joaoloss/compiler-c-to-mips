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

	// Tipos aritméticos são os únicos que participam das conversões implícitas
	// deste trabalho. Structs, void e strings ficam fora das operações.
	public boolean isArithmetic() {
		return this == CHAR_TYPE || this == INT_TYPE || this == FLOAT_TYPE || this == DOUBLE_TYPE;
	}

	// O operador % aceita apenas inteiros. Como só temos char e int no recorte,
	// char também é aceito por promoção inteira para int.
	public boolean isInteger() {
		return this == CHAR_TYPE || this == INT_TYPE;
	}

	// Promoção inteira de C: char sobe para int antes de operadores aritméticos.
	public CType promoteInteger() {
		return this == CHAR_TYPE ? INT_TYPE : this;
	}

	// Conversão aritmética usual do subconjunto: depois da promoção inteira,
	// double domina float, e float domina int.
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
