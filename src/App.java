import java.io.IOException;
import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.tree.*;

import ast.*;
import checker.*;
import parser.*;

public class App {

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            System.err.println("Usage: java App <file.c> [--ast]");
            return;
        }

        boolean printAst = args.length > 1 && "--ast".equals(args[1]);
        CharStream input = CharStreams.fromFileName(args[0]);
        CLexer lexer = new CLexer(input);
        CommonTokenStream tokens = new CommonTokenStream(lexer);
        CParser parser = new CParser(tokens);
        ParseTree tree = parser.program();

        if (parser.getNumberOfSyntaxErrors() > 0) {
            System.err.println("Syntax errors found. Aborting.");
            return;
        }

        SemanticChecker checker = new SemanticChecker();
        try {
            ASTNode ast = checker.visit(tree);
            checker.printTables();
            if (printAst) {
                System.err.print(new AstDotPrinter().print(ast));
            }
        } catch (RuntimeException e) {
            System.err.println(e.getMessage());
        }
    }
}
