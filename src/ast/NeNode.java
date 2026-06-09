package ast;

import typing.TypeInfo;

// Operador !=.
public class NeNode extends BinaryOpNode {
    public NeNode(int line, TypeInfo type, ExpressionNode left, ExpressionNode right) {
        super(line, type, left, right);
    }

    @Override
    protected String operatorLabel() {
        return "!=";
    }
}
