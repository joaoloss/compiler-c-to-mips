import java.io.IOException;
import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.tree.*;

import checker.*;
import parser.*;

public class App {
    
    public static void main(String[] args) throws IOException {
        CharStream input = CharStreams.fromFileName(args[0]);
        CLexer lexer = new CLexer(input);
        CommonTokenStream tokens = new CommonTokenStream(lexer);
        CParser parser = new CParser(tokens);
        ParseTree tree = parser.program();

        if (parser.getNumberOfSyntaxErrors() > 0) {
            System.err.println("Syntax errors found. Aborting.");
            return;
        }

        SemanticChecker semanticChecker = new SemanticChecker();
        try {
            semanticChecker.visit(tree);
            System.out.println("Semantic analysis completed successfully.");
        } catch (RuntimeException e) {
            System.err.println(e.getMessage());
        }
    }
}
