package code;

import java.util.LinkedHashMap;
import java.util.Map;

import typing.CType;
import typing.TypeInfo;

// Valor carregado pela pilha e pela memoria do interpretador.
// A AST já chega tipada; esta classe guarda o tipo junto com o dado runtime.
public class Value {
    private final TypeInfo type;
    private final Object data;

    private Value(TypeInfo type, Object data) {
        this.type = type;
        this.data = data;
    }

    public static Value ofInt(int value) {
        return new Value(TypeInfo.INT, Integer.valueOf(value));
    }

    public static Value ofChar(int value) {
        return new Value(TypeInfo.CHAR, Integer.valueOf(value));
    }

    public static Value ofFloat(double value) {
        return new Value(TypeInfo.FLOAT, Double.valueOf(value));
    }

    public static Value ofDouble(double value) {
        return new Value(TypeInfo.DOUBLE, Double.valueOf(value));
    }

    public static Value ofString(String value) {
        return new Value(TypeInfo.STRING, value);
    }

    public static Value ofVoid() {
        return new Value(TypeInfo.VOID, null);
    }

    public static Value ofStruct(TypeInfo type, Map<String, Value> fields) {
        return new Value(type, new LinkedHashMap<>(fields));
    }

    public TypeInfo getType() {
        return type;
    }

    public boolean isVoid() {
        return type.isVoid();
    }

    public boolean isTrue() {
        // Condições seguem a regra simplificada de C: zero é falso, não-zero é verdadeiro.
        return asInt() != 0;
    }

    public int asInt() {
        if (type.kind == CType.FLOAT_TYPE || type.kind == CType.DOUBLE_TYPE) {
            return (int) asDouble();
        }
        if (type.kind == CType.CHAR_TYPE || type.kind == CType.INT_TYPE) {
            return ((Integer) data).intValue();
        }
        throw new IllegalStateException("value is not numeric: " + type);
    }

    public double asDouble() {
        if (type.kind == CType.FLOAT_TYPE || type.kind == CType.DOUBLE_TYPE) {
            return ((Double) data).doubleValue();
        }
        if (type.kind == CType.CHAR_TYPE || type.kind == CType.INT_TYPE) {
            return ((Integer) data).intValue();
        }
        throw new IllegalStateException("value is not numeric: " + type);
    }

    public String asString() {
        if (type.kind != CType.STRING_TYPE) {
            return toDisplayString();
        }
        return (String) data;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Value> asStruct() {
        if (!type.isStruct()) {
            throw new IllegalStateException("value is not struct: " + type);
        }
        return (Map<String, Value>) data;
    }

    public Value convertTo(TypeInfo target) {
        // CastNode e ImplicitCastNode acabam passando por aqui. Assim, a regra de
        // conversão fica centralizada no valor runtime.
        if (target == null || target.isUnknown() || target.sameType(type)) {
            return copy();
        }
        if (target.isStruct() && type.isStruct()) {
            return copyAs(target);
        }
        switch (target.kind) {
            case CHAR_TYPE:
                return ofChar(asInt());
            case INT_TYPE:
                return ofInt(asInt());
            case FLOAT_TYPE:
                return ofFloat(asDouble());
            case DOUBLE_TYPE:
                return ofDouble(asDouble());
            case STRING_TYPE:
                return ofString(toDisplayString());
            case VOID_TYPE:
                return ofVoid();
            default:
                throw new IllegalStateException("unsupported conversion to " + target);
        }
    }

    public Value copy() {
        // Passagem de parâmetro e atribuição usam cópia para manter semântica por valor.
        return copyAs(type);
    }

    private Value copyAs(TypeInfo newType) {
        if (type.isStruct()) {
            Map<String, Value> copy = new LinkedHashMap<>();
            for (Map.Entry<String, Value> entry : asStruct().entrySet()) {
                copy.put(entry.getKey(), entry.getValue().copy());
            }
            return ofStruct(newType, copy);
        }
        return new Value(newType, data);
    }

    public String toDisplayString() {
        if (type.kind == CType.CHAR_TYPE) {
            return Character.toString((char) asInt());
        }
        if (type.kind == CType.INT_TYPE) {
            return Integer.toString(asInt());
        }
        if (type.kind == CType.FLOAT_TYPE || type.kind == CType.DOUBLE_TYPE) {
            return Double.toString(asDouble());
        }
        if (type.kind == CType.STRING_TYPE) {
            return (String) data;
        }
        if (type.isVoid()) {
            return "";
        }
        return data == null ? "" : data.toString();
    }
}
