package ast;

import typing.TypeInfo;

// Operador *.
public class MulNode extends BinaryOpNode {
    public MulNode(int line, TypeInfo type, ExpressionNode left, ExpressionNode right) {
        super(line, type, left, right);
    }

    @Override
    protected String operatorLabel() {
        return "*";
    }
}
