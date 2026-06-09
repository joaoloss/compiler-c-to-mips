package ast;

import typing.TypeInfo;

// Base das expressões, todas carregando o tipo inferido.
public abstract class ExpressionNode extends ASTNode {
    private final TypeInfo type;

    protected ExpressionNode(int line, TypeInfo type) {
        super(line);
        this.type = type;
    }

    public TypeInfo getType() {
        return type;
    }

    protected String expressionLabel() {
        return getClass().getSimpleName();
    }

    @Override
    public String label() {
        return "(" + type + ") " + expressionLabel();
    }
}
