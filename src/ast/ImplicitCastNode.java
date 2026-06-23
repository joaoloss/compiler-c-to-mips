package ast;

import java.util.List;

import typing.TypeInfo;

// Conversão implícita inserida pela tipagem.
public class ImplicitCastNode extends ExpressionNode {
    private final ExpressionNode expression;

    public ImplicitCastNode(int line, TypeInfo targetType, ExpressionNode expression) {
        super(line, targetType);
        this.expression = expression;
    }

    public ExpressionNode getExpression() {
        return expression;
    }

    @Override
    protected String expressionLabel() {
        return "ImplicitCast";
    }

    @Override
    public List<ASTNode> children() {
        return childList(expression);
    }
}
