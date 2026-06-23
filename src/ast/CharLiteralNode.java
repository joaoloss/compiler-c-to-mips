package ast;

import typing.TypeInfo;

// Literal char.
public class CharLiteralNode extends ExpressionNode {
    private final String value;

    public CharLiteralNode(int line, String value) {
        super(line, TypeInfo.CHAR);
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
