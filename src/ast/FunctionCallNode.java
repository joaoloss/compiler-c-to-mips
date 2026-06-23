package ast;

import java.util.ArrayList;
import java.util.List;

import typing.TypeInfo;

// Chamada de função declarada ou externa.
public class FunctionCallNode extends ExpressionNode {
    private final String functionName;
    private final ExpressionNode callee;
    private final List<ExpressionNode> arguments;

    public FunctionCallNode(int line, String functionName, ExpressionNode callee,
            List<ExpressionNode> arguments, TypeInfo type) {
        super(line, type);
        this.functionName = functionName;
        this.callee = callee;
        this.arguments = new ArrayList<>(arguments);
    }

    public String getFunctionName() {
        return functionName;
    }

    public ExpressionNode getCallee() {
        return callee;
    }

    public List<ExpressionNode> getArguments() {
        return new ArrayList<>(arguments);
    }

    @Override
    protected String expressionLabel() {
        return "Call " + (functionName == null ? "<expr>" : functionName);
    }

    @Override
    public List<ASTNode> children() {
        List<ASTNode> result = childList(callee);
        result.addAll(arguments);
        return result;
    }
}
