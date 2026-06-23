package ast;

import java.util.List;

import typing.TypeInfo;

// Base para operadores binários com dois filhos expressão.
public abstract class BinaryOpNode extends ExpressionNode {
    private final ExpressionNode left;
    private final ExpressionNode right;

    protected BinaryOpNode(int line, TypeInfo type, ExpressionNode left, ExpressionNode right) {
        super(line, type);
        this.left = left;
        this.right = right;
    }

    public ExpressionNode getLeft() {
        return left;
    }

    public ExpressionNode getRight() {
        return right;
    }

    protected abstract String operatorLabel();

    @Override
    protected String expressionLabel() {
        return operatorLabel();
    }

    @Override
    public List<ASTNode> children() {
        return childList(left, right);
    }
}
