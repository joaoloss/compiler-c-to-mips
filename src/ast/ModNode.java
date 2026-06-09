package ast;

import typing.TypeInfo;

// Operador %.
public class ModNode extends BinaryOpNode {
    public ModNode(int line, TypeInfo type, ExpressionNode left, ExpressionNode right) {
        super(line, type, left, right);
    }

    @Override
    protected String operatorLabel() {
        return "%";
    }
}
