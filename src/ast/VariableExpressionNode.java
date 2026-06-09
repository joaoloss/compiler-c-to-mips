package ast;

import typing.TypeInfo;

// Uso de identificador como expressão.
public class VariableExpressionNode extends ExpressionNode {
    private final String name;

    public VariableExpressionNode(int line, String name, TypeInfo type) {
        super(line, type);
        this.name = name;
    }

    public String getName() {
        return name;
    }

    @Override
    protected String expressionLabel() {
        return name;
    }
}
