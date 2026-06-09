package ast;

import typing.TypeInfo;

// Parâmetro formal de função.
public class ParameterNode extends ASTNode {
    private final String name;
    private final TypeInfo type;

    public ParameterNode(int line, String name, TypeInfo type) {
        super(line);
        this.name = name;
        this.type = type;
    }

    public String getName() {
        return name;
    }

    public TypeInfo getType() {
        return type;
    }

    @Override
    public String label() {
        return "Param " + (name == null ? "<unnamed>" : name) + " : " + type;
    }
}
