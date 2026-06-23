package ast;

import typing.TypeInfo;

// Literal decimal, tipado como float pelo lexer atual.
public class FloatLiteralNode extends ExpressionNode {
    private final String value;

    public FloatLiteralNode(int line, String value) {
        super(line, TypeInfo.FLOAT);
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    @Override
    protected String expressionLabel() {
        return value;
    }
}
