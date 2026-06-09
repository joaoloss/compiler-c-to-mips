package ast;

import typing.TypeInfo;

// Operador /.
public class DivNode extends BinaryOpNode {
    public DivNode(int line, TypeInfo type, ExpressionNode left, ExpressionNode right) {
        super(line, type, left, right);
    }

    @Override
    protected String operatorLabel() {
        return "/";
    }
}
