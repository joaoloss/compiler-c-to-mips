package ast;

import java.util.List;

import typing.TypeInfo;

// Definição completa de função com parâmetros e corpo.
public class FunctionDefinitionNode extends DeclarationNode {
    private final String name;
    private final TypeInfo returnType;
    private final List<ParameterNode> parameters;
    private final BlockNode body;

    public FunctionDefinitionNode(int line, String name, TypeInfo returnType,
            List<ParameterNode> parameters, BlockNode body) {
        super(line);
        this.name = name;
        this.returnType = returnType;
        this.parameters = new java.util.ArrayList<>(parameters);
        this.body = body;
    }

    public String getName() {
        return name;
    }

    public TypeInfo getReturnType() {
        return returnType;
    }

    public List<ParameterNode> getParameters() {
        return new java.util.ArrayList<>(parameters);
    }

    public BlockNode getBody() {
        return body;
    }

    @Override
    public String label() {
        return "Function " + name + " -> " + returnType;
    }

    @Override
    public List<ASTNode> children() {
        List<ASTNode> result = copyChildren(parameters);
        result.add(body);
        return result;
    }
}
