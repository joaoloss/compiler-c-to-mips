import java.io.IOException;
import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.tree.*;

import ast.*;
import checker.*;
import code.Interpreter;
import parser.*;

public class App {

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            System.err.println("Usage: java App <file.c> [--ast] [--run]");
            return;
        }

        boolean printAst = false;
        boolean runProgram = false;
        for (int i = 1; i < args.length; i++) {
            if ("--ast".equals(args[i])) {
                printAst = true;
            } else if ("--run".equals(args[i])) {
                runProgram = true;
            } else {
                System.err.println("Unknown option: " + args[i]);
                return;
            }
        }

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
            if (!runProgram) {
                checker.printTables();
            }
            if (printAst) {
                System.err.print(new AstDotPrinter().print(ast));
            }
            if (runProgram) {
                new Interpreter().execute((ProgramNode) ast);
            }
        } catch (RuntimeException e) {
            System.err.println(e.getMessage());
        }
    }
}
