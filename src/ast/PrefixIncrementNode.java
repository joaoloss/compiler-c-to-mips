package ast;

import typing.TypeInfo;

// Incremento pré-fixado.
public class PrefixIncrementNode extends UnaryExpressionNode {
    public PrefixIncrementNode(int line, TypeInfo type, ExpressionNode expression) {
        super(line, type, expression);
    }

    @Override
    protected String operatorLabel() {
        return "++pre";
    }
}
