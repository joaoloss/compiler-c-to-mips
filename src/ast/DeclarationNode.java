package ast;

// Base das declarações globais e locais.
public abstract class DeclarationNode extends ASTNode {
    protected DeclarationNode(int line) {
        super(line);
    }
}
