package ast;

import typing.TypeInfo;

// Operador <=.
public class LeNode extends BinaryOpNode {
    public LeNode(int line, TypeInfo type, ExpressionNode left, ExpressionNode right) {
        super(line, type, left, right);
    }

    @Override
    protected String operatorLabel() {
        return "<=";
    }
}
