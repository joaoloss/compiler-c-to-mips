package ast;

import typing.TypeInfo;

// Decremento pós-fixado.
public class PostfixDecrementNode extends UnaryExpressionNode {
    public PostfixDecrementNode(int line, TypeInfo type, ExpressionNode expression) {
        super(line, type, expression);
    }

    @Override
    protected String operatorLabel() {
        return "post--";
    }
}
