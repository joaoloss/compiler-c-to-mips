package ast;

import typing.TypeInfo;

// Incremento pós-fixado.
public class PostfixIncrementNode extends UnaryExpressionNode {
    public PostfixIncrementNode(int line, TypeInfo type, ExpressionNode expression) {
        super(line, type, expression);
    }

    @Override
    protected String operatorLabel() {
        return "post++";
    }
}
