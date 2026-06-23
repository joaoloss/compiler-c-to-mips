package ast;

import java.util.List;

import typing.TypeInfo;

// Base para operadores unários.
public abstract class UnaryExpressionNode extends ExpressionNode {
    private final ExpressionNode expression;

    protected UnaryExpressionNode(int line, TypeInfo type, ExpressionNode expression) {
        super(line, type);
        this.expression = expression;
    }

    public ExpressionNode getExpression() {
        return expression;
    }

    protected abstract String operatorLabel();

    @Override
    protected String expressionLabel() {
        return operatorLabel();
    }

    @Override
    public List<ASTNode> children() {
        return childList(expression);
    }
}
