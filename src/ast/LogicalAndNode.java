package ast;

import typing.TypeInfo;

// Operador &&.
public class LogicalAndNode extends BinaryOpNode {
    public LogicalAndNode(int line, ExpressionNode left, ExpressionNode right) {
        super(line, TypeInfo.INT, left, right);
    }

    @Override
    protected String operatorLabel() {
        return "&&";
    }
}
