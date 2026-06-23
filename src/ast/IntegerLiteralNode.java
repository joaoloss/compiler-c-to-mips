package ast;

import typing.TypeInfo;

// Literal inteiro.
public class IntegerLiteralNode extends ExpressionNode {
    private final String value;

    public IntegerLiteralNode(int line, String value) {
        super(line, TypeInfo.INT);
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
