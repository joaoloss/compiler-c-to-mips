package ast;

import typing.TypeInfo;

// Operador unário +.
public class UnaryPlusNode extends UnaryExpressionNode {
    public UnaryPlusNode(int line, TypeInfo type, ExpressionNode expression) {
        super(line, type, expression);
    }

    @Override
    protected String operatorLabel() {
        return "+";
    }
}
