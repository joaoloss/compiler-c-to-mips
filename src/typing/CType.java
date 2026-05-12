package typing;
// Enumeração dos tipos primitivos que podem existir em EZLang.

import parser.CLexer;

public enum CType {
	INT_TYPE,
    BOOL_TYPE,
    FLOAT_TYPE,
	DOUBLE_TYPE,
	CHAR_TYPE,
	STRUCT_TYPE,
	VOID_TYPE

    public static CType getVarType(int lexerTokenType)
    {
		switch(lexerTokenType) {
			case CLexer.INT:	return INT_TYPE;
			case CLexer.BOOL:   return BOOL_TYPE;
			case CLexer.STRING: return STR_TYPE;
			case CLexer.FLOAT: 	return FLOAT_TYPE;
			case CLexer.DOUBLE: return DOUBLE_TYPE;
			case CLexer.CHAR:   return CHAR_TYPE;
			case CLexer.STRUCT: return STRUCT_TYPE;
			case CLexer.VOID:   return VOID_TYPE;
		}
        return null;
    }

	public String toString() {
		switch(this) {
			case INT_TYPE:	return "int";
			case REAL_TYPE: return "real";
			case BOOL_TYPE: return "bool";
			case STR_TYPE: 	return "string";
			case FLOAT_TYPE: return "float";
			case DOUBLE_TYPE: return "double";
			case CHAR_TYPE: return "char";
			case STRUCT_TYPE: return "struct";
			case VOID_TYPE: return "void";
		}
        return null;
	}
}