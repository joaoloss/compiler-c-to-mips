package ast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// Nó base da AST com linha, label DOT e filhos ordenados.
public abstract class ASTNode {
    private final int line;

    protected ASTNode(int line) {
        this.line = line;
    }

    public int getLine() {
        return line;
    }

    public String label() {
        return getClass().getSimpleName();
    }

    public List<ASTNode> children() {
        return Collections.emptyList();
    }

    protected static List<ASTNode> childList(ASTNode... nodes) {
        List<ASTNode> result = new ArrayList<>();
        for (ASTNode node : nodes) {
            if (node != null) result.add(node);
        }
        return result;
    }

    protected static List<ASTNode> copyChildren(List<? extends ASTNode> nodes) {
        return new ArrayList<>(nodes);
    }
}
