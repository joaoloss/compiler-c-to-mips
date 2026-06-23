package ast;

import java.util.List;

// Statement if com else opcional.
public class IfNode extends StatementNode {
    private final ExpressionNode condition;
    private final StatementNode thenBranch;
    private final StatementNode elseBranch;

    public IfNode(int line, ExpressionNode condition, StatementNode thenBranch, StatementNode elseBranch) {
        super(line);
        this.condition = condition;
        this.thenBranch = thenBranch;
        this.elseBranch = elseBranch;
    }

    public ExpressionNode getCondition() {
        return condition;
    }

    public StatementNode getThenBranch() {
        return thenBranch;
    }

    public StatementNode getElseBranch() {
        return elseBranch;
    }

    @Override
    public String label() {
        return "If";
    }

    @Override
    public List<ASTNode> children() {
        return childList(condition, thenBranch, elseBranch);
    }
}
