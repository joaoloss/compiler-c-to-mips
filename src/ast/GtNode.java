package ast;

import typing.TypeInfo;

// Operador >.
public class GtNode extends BinaryOpNode {
    public GtNode(int line, TypeInfo type, ExpressionNode left, ExpressionNode right) {
        super(line, type, left, right);
    }

    @Override
    protected String operatorLabel() {
        return ">";
    }
}
