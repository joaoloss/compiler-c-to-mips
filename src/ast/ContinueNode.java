package ast;

// Statement continue.
public class ContinueNode extends StatementNode {
    public ContinueNode(int line) {
        super(line);
    }

    @Override
    public String label() {
        return "Continue";
    }
}
