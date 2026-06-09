package ast;

import typing.TypeInfo;

// Operador >=.
public class GeNode extends BinaryOpNode {
    public GeNode(int line, TypeInfo type, ExpressionNode left, ExpressionNode right) {
        super(line, type, left, right);
    }

    @Override
    protected String operatorLabel() {
        return ">=";
    }
}
