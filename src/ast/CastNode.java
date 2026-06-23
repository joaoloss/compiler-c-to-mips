package ast;

import java.util.List;

import typing.TypeInfo;

// Cast explícito escrito no código-fonte.
public class CastNode extends ExpressionNode {
    private final ExpressionNode expression;

    public CastNode(int line, TypeInfo targetType, ExpressionNode expression) {
        super(line, targetType);
        this.expression = expression;
    }

    public ExpressionNode getExpression() {
        return expression;
    }

    @Override
    protected String expressionLabel() {
        return "Cast";
    }

    @Override
    public List<ASTNode> children() {
        return childList(expression);
    }
}
