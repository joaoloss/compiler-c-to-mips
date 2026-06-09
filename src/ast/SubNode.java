package ast;

import typing.TypeInfo;

// Operador -.
public class SubNode extends BinaryOpNode {
    public SubNode(int line, TypeInfo type, ExpressionNode left, ExpressionNode right) {
        super(line, type, left, right);
    }

    @Override
    protected String operatorLabel() {
        return "-";
    }
}
