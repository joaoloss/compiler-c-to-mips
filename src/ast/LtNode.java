package ast;

import typing.TypeInfo;

// Operador <.
public class LtNode extends BinaryOpNode {
    public LtNode(int line, TypeInfo type, ExpressionNode left, ExpressionNode right) {
        super(line, type, left, right);
    }

    @Override
    protected String operatorLabel() {
        return "<";
    }
}
