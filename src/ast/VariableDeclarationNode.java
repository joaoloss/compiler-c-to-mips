package ast;

import java.util.List;

import typing.TypeInfo;

// Declaração de variável com inicializador opcional.
public class VariableDeclarationNode extends DeclarationNode {
    private final String name;
    private final TypeInfo type;
    private final ExpressionNode initializer;

    public VariableDeclarationNode(int line, String name, TypeInfo type, ExpressionNode initializer) {
        super(line);
        this.name = name;
        this.type = type;
        this.initializer = initializer;
    }

    public String getName() {
        return name;
    }

    public TypeInfo getType() {
        return type;
    }

    public ExpressionNode getInitializer() {
        return initializer;
    }

    @Override
    public String label() {
        return "Decl " + name + " : " + type;
    }

    @Override
    public List<ASTNode> children() {
        return childList(initializer);
    }
}
