package ast;

import typing.TypeInfo;

// Operador unário !.
public class LogicalNotNode extends UnaryExpressionNode {
    public LogicalNotNode(int line, ExpressionNode expression) {
        super(line, TypeInfo.INT, expression);
    }

    @Override
    protected String operatorLabel() {
        return "!";
    }
}
