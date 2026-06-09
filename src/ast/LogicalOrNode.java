package ast;

import typing.TypeInfo;

// Operador ||.
public class LogicalOrNode extends BinaryOpNode {
    public LogicalOrNode(int line, ExpressionNode left, ExpressionNode right) {
        super(line, TypeInfo.INT, left, right);
    }

    @Override
    protected String operatorLabel() {
        return "||";
    }
}
