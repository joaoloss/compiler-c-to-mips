package ast;

import java.util.List;

// Declaração nominal ou anônima de struct.
public class StructDeclarationNode extends DeclarationNode {
    private final String name;
    private final List<StructFieldNode> fields;

    public StructDeclarationNode(int line, String name, List<StructFieldNode> fields) {
        super(line);
        this.name = name;
        this.fields = new java.util.ArrayList<>(fields);
    }

    public String getName() {
        return name;
    }

    public List<StructFieldNode> getFields() {
        return new java.util.ArrayList<>(fields);
    }

    @Override
    public String label() {
        return "Struct " + name;
    }

    @Override
    public List<ASTNode> children() {
        return copyChildren(fields);
    }
}
