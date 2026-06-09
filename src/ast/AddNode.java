package ast;

import typing.TypeInfo;

// Operador +.
public class AddNode extends BinaryOpNode {
    public AddNode(int line, TypeInfo type, ExpressionNode left, ExpressionNode right) {
        super(line, type, left, right);
    }

    @Override
    protected String operatorLabel() {
        return "+";
    }
}
