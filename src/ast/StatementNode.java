package ast;

// Base dos comandos executáveis da linguagem.
public abstract class StatementNode extends ASTNode {
    protected StatementNode(int line) {
        super(line);
    }
}
