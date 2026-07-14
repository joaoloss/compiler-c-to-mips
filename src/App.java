import java.io.IOException;
import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.tree.*;

import ast.*;
import checker.*;
import code.Interpreter;
import mips.MipsCodeGenerator;
import parser.*;

public class App {

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            System.err.println("Usage: java App <file.c> [--ast] [--run] [--mips]");
            return;
        }

        // Entrega 06: --run aciona o interpretador depois do front-end.
        // --ast continua independente para permitir depurar a AST executada.
        // Entrega 07: --mips aciona o back-end que emite assembly MIPS.
        boolean printAst = false;
        boolean runProgram = false;
        boolean generateMips = false;
        for (int i = 1; i < args.length; i++) {
            if ("--ast".equals(args[i])) {
                printAst = true;
            } else if ("--run".equals(args[i])) {
                runProgram = true;
            } else if ("--mips".equals(args[i])) {
                generateMips = true;
            } else {
                System.err.println("Unknown option: " + args[i]);
                return;
            }
        }
        if (runProgram && generateMips) {
            System.err.println("Options --run and --mips cannot be used together.");
            return;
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
            // Em modo de execução ou geração, o stdout pertence ao programa/assembly.
            // Por isso as tabelas semânticas continuam aparecendo apenas no modo antigo.
            if (!runProgram && !generateMips) {
                checker.printTables();
            }
            if (printAst) {
                System.err.print(new AstDotPrinter().print(ast));
            }
            if (runProgram) {
                new Interpreter().execute((ProgramNode) ast);
            }
            if (generateMips) {
                System.out.print(new MipsCodeGenerator().generate((ProgramNode) ast));
            }
        } catch (RuntimeException e) {
            System.err.println(e.getMessage());
        }
    }
}
