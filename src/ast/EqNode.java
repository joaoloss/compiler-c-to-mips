package ast;

import typing.TypeInfo;

// Operador ==.
public class EqNode extends BinaryOpNode {
    public EqNode(int line, TypeInfo type, ExpressionNode left, ExpressionNode right) {
        super(line, type, left, right);
    }

    @Override
    protected String operatorLabel() {
        return "==";
    }
}
