package ast;

import java.util.List;

import typing.TypeInfo;

// Operador condicional ternário.
public class TernaryNode extends ExpressionNode {
    private final ExpressionNode condition;
    private final ExpressionNode trueExpression;
    private final ExpressionNode falseExpression;

    public TernaryNode(int line, ExpressionNode condition, ExpressionNode trueExpression,
            ExpressionNode falseExpression, TypeInfo type) {
        super(line, type);
        this.condition = condition;
        this.trueExpression = trueExpression;
        this.falseExpression = falseExpression;
    }

    public ExpressionNode getCondition() {
        return condition;
    }

    public ExpressionNode getTrueExpression() {
        return trueExpression;
    }

    public ExpressionNode getFalseExpression() {
        return falseExpression;
    }

    @Override
    protected String expressionLabel() {
        return "?:";
    }

    @Override
    public List<ASTNode> children() {
        return childList(condition, trueExpression, falseExpression);
    }
}
