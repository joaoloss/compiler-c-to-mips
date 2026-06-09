package ast;

import typing.TypeInfo;

// Operador unário -.
public class UnaryMinusNode extends UnaryExpressionNode {
    public UnaryMinusNode(int line, TypeInfo type, ExpressionNode expression) {
        super(line, type, expression);
    }

    @Override
    protected String operatorLabel() {
        return "-";
    }
}
