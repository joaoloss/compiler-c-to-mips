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
	//
	// A gramática reconhece tipos como tokens do lexer (CLexer.INT, CLexer.FLOAT,
	// etc.). O checker não trabalha diretamente com números de token; ele trabalha
	// com esta enumeração. Esta função faz a tradução:
	//
	//   token INT    -> CType.INT_TYPE
	//   token DOUBLE -> CType.DOUBLE_TYPE
	//
	// Struct é um caso especial: aqui só conseguimos dizer "é uma struct".
	// O nome da struct ("Point", "Node", etc.) é preservado depois em TypeInfo.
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
	//
	// Estes tipos podem aparecer em expressões como:
	//   a + b
	//   a < b
	//   if (a)
	//
	// Struct, void e string literal ficam fora porque:
	//   - struct não tem operação aritmética direta neste recorte;
	//   - void não representa valor manipulável;
	//   - string literal foi modelada como tipo interno permitido só em chamada.
	public boolean isArithmetic() {
		return this == CHAR_TYPE || this == INT_TYPE || this == FLOAT_TYPE || this == DOUBLE_TYPE;
	}

	// Define os tipos aceitos pelo operador de resto (%).
	//
	// Em C, % não aceita float/double. Ele exige inteiros. Como nosso recorte
	// tem apenas char e int como inteiros, aceitamos:
	//   int % int
	//   char % int
	//   char % char
	//
	// O char entra porque sofre promoção inteira antes da operação.
	public boolean isInteger() {
		return this == CHAR_TYPE || this == INT_TYPE;
	}

	// Implementa a promoção inteira usada antes de operadores aritméticos.
	//
	// Em C, tipos inteiros menores que int são promovidos para int antes da
	// operação. Como só temos char abaixo de int, a regra implementada é:
	//   char -> int
	//   int/float/double permanecem como estão
	//
	// Exemplo:
	//   'a' + 1
	// é tratado como:
	//   int + int
	public CType promoteInteger() {
		return this == CHAR_TYPE ? INT_TYPE : this;
	}

	// Implementa a "usual arithmetic conversion" simplificada.
	//
	// Esta é a regra que decide o tipo resultante de uma operação binária
	// aritmética depois da promoção inteira:
	//
	//   char + int      -> int
	//   int + float     -> float
	//   float + double  -> double
	//
	// A ordem de dominância deste recorte é:
	//   double > float > int
	//
	// Se algum dos lados não for aritmético, retornamos null. O SemanticChecker
	// transforma esse caso em erro semântico com linha e operador.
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

	// Forma textual do tipo usada nas mensagens de erro e na impressão da
	// tabela de símbolos. Mantemos os nomes iguais ao código C de entrada.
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
