package ast;

import java.util.List;

// Bloco com declarações e statements na ordem em que aparecem.
public class BlockNode extends StatementNode {
    private final List<ASTNode> items;

    public BlockNode(int line, List<ASTNode> items) {
        super(line);
        this.items = copyChildren(items);
    }

    public List<ASTNode> getItems() {
        return copyChildren(items);
    }

    @Override
    public String label() {
        return "Block";
    }

    @Override
    public List<ASTNode> children() {
        return copyChildren(items);
    }
}
