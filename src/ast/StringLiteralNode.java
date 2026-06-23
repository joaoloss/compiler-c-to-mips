package ast;

import typing.TypeInfo;

// Literal de string permitido apenas em argumentos de chamada.
public class StringLiteralNode extends ExpressionNode {
    private final String value;

    public StringLiteralNode(int line, String value) {
        super(line, TypeInfo.STRING);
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
