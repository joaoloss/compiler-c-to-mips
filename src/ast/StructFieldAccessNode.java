package ast;

import java.util.List;

import typing.TypeInfo;

// Acesso a campo de struct via operador ponto.
public class StructFieldAccessNode extends ExpressionNode {
    private final ExpressionNode base;
    private final String fieldName;

    public StructFieldAccessNode(int line, ExpressionNode base, String fieldName, TypeInfo type) {
        super(line, type);
        this.base = base;
        this.fieldName = fieldName;
    }

    public ExpressionNode getBase() {
        return base;
    }

    public String getFieldName() {
        return fieldName;
    }

    @Override
    protected String expressionLabel() {
        return "." + fieldName;
    }

    @Override
    public List<ASTNode> children() {
        return childList(base);
    }
}
