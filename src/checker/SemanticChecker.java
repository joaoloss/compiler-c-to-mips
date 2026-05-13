package checker;

import parser.CParserBaseVisitor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Stack;

import org.antlr.v4.runtime.Token;
import org.stringtemplate.v4.compiler.CodeGenerator.primary_return;

import parser.CParser;
import typing.CType;

public class SemanticChecker extends CParserBaseVisitor<Void> {
    private static class VarEntry {
        String varId;
        public CType type;
        public int lineDeclared;
    }

    private static class FuncEntry {
        String funcId;
        public CType returnType;
        public List<CType> paramTypes = new ArrayList<>();
        public int lineDeclared;
    }

    private static class StructEntry {
        String structId;
        public Map<String, CType> fields = new LinkedHashMap<>();
        public int lineDeclared;
    }

    private static class SymbolTable {
        Map<String, VarEntry> variables = new LinkedHashMap<>();
        Map<String, FuncEntry> functions = new LinkedHashMap<>();
        Map<String, StructEntry> structs = new LinkedHashMap<>();
    }

    private Stack<SymbolTable> symbolsTablesStack = new Stack<>();
    private Set<String> stringsTable = new LinkedHashSet<>();

    private void checkEntry(Token t) {
        String id = t.getText();
        int stackSize = symbolsTablesStack.size();
        for (int i = stackSize - 1; i >= 0; i--) {
            SymbolTable st = symbolsTablesStack.get(i);
            if (st.variables.containsKey(id)
                || st.functions.containsKey(id)
                || st.structs.containsKey(id)) {
                return;
            }
        }
        throw new RuntimeException("Error: Identifier '" + id + "' not declared at line " + t.getLine());
    }

    // @Override
    // public Void visitSimple_declarator(CParser.Simple_declaratorContext ctx) {
    //     String id = ctx.IDENTIFIER().getText();
    //     int line = ctx.IDENTIFIER().getSymbol().getLine();
    //     String type = ctx.IDENTIFIER().getText();
    //     System.out.println(type);

    //     System.out.println("Declaring variable '" + id + "' of type '" + CType.getType(type) + "' at line " + line);

    //     SymbolTable currentTable = null;
    //     int currentStackSize = symbolsTablesStack.size();
    //     if (currentStackSize == 0) {
    //         currentTable = new SymbolTable();
    //     } else {
    //         currentTable = symbolsTablesStack.get(currentStackSize - 1);
    //     }

    //     if (currentTable.variables.containsKey(id)
    //         || currentTable.functions.containsKey(id)
    //         || currentTable.structs.containsKey(id)) {
    //         throw new RuntimeException("Error: Identifier '" + id + "' already declared at line " + ctx.IDENTIFIER().getSymbol().getLine());
    //     }
    //     VarEntry varEntry = new VarEntry();
    //     varEntry.varId = id;
    //     varEntry.type = CType.getType(type);
    //     varEntry.lineDeclared = ctx.IDENTIFIER().getSymbol().getLine();
    //     currentTable.variables.put(id, varEntry);

    //     return null;
    // }

    @Override
    public Void visitInit_declarator_list(CParser.Init_declarator_listContext ctx) {
        for (CParser.Init_declaratorContext initDeclCtx : ctx.init_declarator()) {
            visit(initDeclCtx);
        }
        return null;
    }

    @Override
    public Void visitDeclaration(CParser.DeclarationContext ctx) {
        String type = ctx.type_specifier().getText();
        int line = ctx.getStart().getLine();
        visit(ctx.init_declarator_list());
        
        return null;
    }
}
