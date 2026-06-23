package ast;

import java.util.ArrayList;
import java.util.List;

import typing.TypeInfo;

// Expressão com operador vírgula; o tipo é o da última expressão.
public class CommaExpressionNode extends ExpressionNode {
    private final List<ExpressionNode> expressions;

    public CommaExpressionNode(int line, List<ExpressionNode> expressions, TypeInfo type) {
        super(line, type);
        this.expressions = new ArrayList<>(expressions);
    }

    public List<ExpressionNode> getExpressions() {
        return new ArrayList<>(expressions);
    }

    @Override
    protected String expressionLabel() {
        return ",";
    }

    @Override
    public List<ASTNode> children() {
        return copyChildren(expressions);
    }
}
