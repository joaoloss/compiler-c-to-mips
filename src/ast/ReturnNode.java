package ast;

import java.util.List;

// Statement return com expressão opcional.
public class ReturnNode extends StatementNode {
    private final ExpressionNode expression;

    public ReturnNode(int line, ExpressionNode expression) {
        super(line);
        this.expression = expression;
    }

    public ExpressionNode getExpression() {
        return expression;
    }

    @Override
    public String label() {
        return "Return";
    }

    @Override
    public List<ASTNode> children() {
        return childList(expression);
    }
}
