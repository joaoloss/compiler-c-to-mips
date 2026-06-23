package ast;

import java.util.List;

import typing.TypeInfo;

// Expressão de atribuição simples ou composta.
public class AssignmentNode extends ExpressionNode {
    private final String operator;
    private final ExpressionNode left;
    private final ExpressionNode right;

    public AssignmentNode(int line, String operator, ExpressionNode left, ExpressionNode right, TypeInfo type) {
        super(line, type);
        this.operator = operator;
        this.left = left;
        this.right = right;
    }

    public String getOperator() {
        return operator;
    }

    public ExpressionNode getLeft() {
        return left;
    }

    public ExpressionNode getRight() {
        return right;
    }

    @Override
    protected String expressionLabel() {
        return operator;
    }

    @Override
    public List<ASTNode> children() {
        return childList(left, right);
    }
}
