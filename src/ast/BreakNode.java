package ast;

// Statement break.
public class BreakNode extends StatementNode {
    public BreakNode(int line) {
        super(line);
    }

    @Override
    public String label() {
        return "Break";
    }
}
