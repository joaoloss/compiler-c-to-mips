package ast;

import java.util.List;

// Agrupa nós gerados por uma única declaração sintática.
public class DeclarationListNode extends DeclarationNode {
    private final List<DeclarationNode> declarations;

    public DeclarationListNode(int line, List<DeclarationNode> declarations) {
        super(line);
        this.declarations = new java.util.ArrayList<>(declarations);
    }

    public List<DeclarationNode> getDeclarations() {
        return new java.util.ArrayList<>(declarations);
    }

    @Override
    public String label() {
        return "DeclarationList";
    }

    @Override
    public List<ASTNode> children() {
        return copyChildren(declarations);
    }
}
