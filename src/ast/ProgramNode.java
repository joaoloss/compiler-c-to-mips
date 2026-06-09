package ast;

import java.util.List;

// Raiz da AST, contendo declarações globais e definições de funções.
public class ProgramNode extends ASTNode {
    private final List<ASTNode> externalDeclarations;

    public ProgramNode(int line, List<ASTNode> externalDeclarations) {
        super(line);
        this.externalDeclarations = copyChildren(externalDeclarations);
    }

    public List<ASTNode> getExternalDeclarations() {
        return copyChildren(externalDeclarations);
    }

    @Override
    public String label() {
        return "Program";
    }

    @Override
    public List<ASTNode> children() {
        return copyChildren(externalDeclarations);
    }
}
