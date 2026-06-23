package ast;

import java.util.List;

// Statement que avalia uma expressão.
public class ExpressionStatementNode extends StatementNode {
    private final ExpressionNode expression;

    public ExpressionStatementNode(int line, ExpressionNode expression) {
        super(line);
        this.expression = expression;
    }

    public ExpressionNode getExpression() {
        return expression;
    }

    @Override
    public String label() {
        return "ExpressionStatement";
    }

    @Override
    public List<ASTNode> children() {
        return childList(expression);
    }
}
