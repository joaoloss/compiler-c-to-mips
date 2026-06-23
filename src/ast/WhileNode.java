package ast;

import java.util.List;

// Statement while com condição escalar e corpo.
public class WhileNode extends StatementNode {
    private final ExpressionNode condition;
    private final StatementNode body;

    public WhileNode(int line, ExpressionNode condition, StatementNode body) {
        super(line);
        this.condition = condition;
        this.body = body;
    }

    public ExpressionNode getCondition() {
        return condition;
    }

    public StatementNode getBody() {
        return body;
    }

    @Override
    public String label() {
        return "While";
    }

    @Override
    public List<ASTNode> children() {
        return childList(condition, body);
    }
}
