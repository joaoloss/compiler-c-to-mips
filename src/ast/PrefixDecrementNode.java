package ast;

import typing.TypeInfo;

// Decremento pré-fixado.
public class PrefixDecrementNode extends UnaryExpressionNode {
    public PrefixDecrementNode(int line, TypeInfo type, ExpressionNode expression) {
        super(line, type, expression);
    }

    @Override
    protected String operatorLabel() {
        return "--pre";
    }
}
