package ast;

import java.util.List;

import typing.TypeInfo;

// Protótipo de função declarado sem corpo.
public class FunctionPrototypeNode extends DeclarationNode {
    private final String name;
    private final TypeInfo returnType;
    private final List<ParameterNode> parameters;

    public FunctionPrototypeNode(int line, String name, TypeInfo returnType,
            List<ParameterNode> parameters) {
        super(line);
        this.name = name;
        this.returnType = returnType;
        this.parameters = new java.util.ArrayList<>(parameters);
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

    @Override
    public String label() {
        return "Prototype " + name + " -> " + returnType;
    }

    @Override
    public List<ASTNode> children() {
        return copyChildren(parameters);
    }
}
