package ast;

import typing.TypeInfo;

// Campo declarado dentro de uma struct.
public class StructFieldNode extends ASTNode {
    private final String name;
    private final TypeInfo type;

    public StructFieldNode(int line, String name, TypeInfo type) {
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
        return "Field " + name + " : " + type;
    }
}
