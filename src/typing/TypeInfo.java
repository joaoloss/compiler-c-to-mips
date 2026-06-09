package typing;

// Tipo semântico completo: CType básico e tag nominal para structs.
public class TypeInfo {
    public static final TypeInfo INT = new TypeInfo(CType.INT_TYPE, null);
    public static final TypeInfo FLOAT = new TypeInfo(CType.FLOAT_TYPE, null);
    public static final TypeInfo DOUBLE = new TypeInfo(CType.DOUBLE_TYPE, null);
    public static final TypeInfo CHAR = new TypeInfo(CType.CHAR_TYPE, null);
    public static final TypeInfo VOID = new TypeInfo(CType.VOID_TYPE, null);
    public static final TypeInfo STRING = new TypeInfo(CType.STRING_TYPE, null);
    public static final TypeInfo UNKNOWN = new TypeInfo(null, null);

    public final CType kind;
    public final String structName;

    private TypeInfo(CType kind, String structName) {
        this.kind = kind;
        this.structName = structName;
    }

    // Cria tipos sem metadado extra.
    public static TypeInfo of(CType kind) {
        if (kind == null) return UNKNOWN;
        switch (kind) {
            case INT_TYPE: return INT;
            case FLOAT_TYPE: return FLOAT;
            case DOUBLE_TYPE: return DOUBLE;
            case CHAR_TYPE: return CHAR;
            case VOID_TYPE: return VOID;
            case STRING_TYPE: return STRING;
            case STRUCT_TYPE: return struct(null);
        }
        return UNKNOWN;
    }

    // Cria uma referência nominal a struct.
    public static TypeInfo struct(String name) {
        return new TypeInfo(CType.STRUCT_TYPE, name);
    }

    // Tipo desconhecido usado como fallback defensivo.
    public boolean isUnknown() {
        return kind == null;
    }

    // Verifica se o tipo pode participar das regras aritméticas.
    public boolean isArithmetic() {
        return kind != null && kind.isArithmetic();
    }

    // Verifica se o tipo é inteiro para o operador %.
    public boolean isInteger() {
        return kind != null && kind.isInteger();
    }

    // Usado para bloquear variáveis void e validar returns void.
    public boolean isVoid() {
        return kind == CType.VOID_TYPE;
    }

    // Identifica structs para bloquear operações e resolver campos.
    public boolean isStruct() {
        return kind == CType.STRUCT_TYPE;
    }

    // Compara compatibilidade nominal de structs.
    public boolean sameStruct(TypeInfo that) {
        if (that == null || !this.isStruct() || !that.isStruct()) return false;
        if (this.structName == null || that.structName == null) return true;
        return this.structName.equals(that.structName);
    }

    // Compara igualdade semântica entre tipos completos.
    public boolean sameType(TypeInfo that) {
        if (that == null) return false;
        if (this.isUnknown() || that.isUnknown()) return this.isUnknown() && that.isUnknown();
        if (this.isStruct() || that.isStruct()) return this.sameStruct(that);
        return this.kind == that.kind;
    }

    // Texto usado em mensagens, tabelas e DOT.
    @Override
    public String toString() {
        if (isUnknown()) return "unknown";
        if (isStruct() && structName != null) return "struct " + structName;
        return kind.toString();
    }
}
