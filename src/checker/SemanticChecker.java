package checker;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Stack;

import org.antlr.v4.runtime.Token;

import parser.CParser;
import parser.CParserBaseVisitor;
import typing.CType;

// Visitor sobre a AST gerada pelo ANTLR que realiza a análise semântica.
// Retorna CType em cada visitante de expressão para permitir inferência de tipos.
public class SemanticChecker extends CParserBaseVisitor<CType> {

    // Entradas da tabela de símbolos
    private static class VarEntry {
        String varId;
        CType type;
        int lineDeclared;
    }

    private static class FuncEntry {
        String funcId;
        CType returnType;
        List<CType> paramTypes = new ArrayList<>();
        int lineDeclared;
    }

    private static class StructEntry {
        String structId;
        Map<String, CType> fields = new LinkedHashMap<>(); // preserva ordem de declaração
        int lineDeclared;
    }

    // Cada entrada da pilha representa um escopo (global, função, bloco)
    private static class SymbolTable {
        Map<String, VarEntry> variables = new LinkedHashMap<>();
        Map<String, FuncEntry> functions = new LinkedHashMap<>();
        Map<String, StructEntry> structs = new LinkedHashMap<>();
    }

    // Pilha de escopos: topo = escopo atual, base (índice 0) = escopo global
    private final Stack<SymbolTable> symbolsTablesStack = new Stack<>();

    // A tabela de strings é global e acumulativa por questão de simplicidade e eficiência (strings
    // literais são imutáveis e podem ser compartilhadas entre escopos)
    private final Set<String> stringsTable = new LinkedHashSet<>();

    // Propagam contexto entre visitantes que não conseguem passar valores diretamente
    private CType currentDeclType;       // tipo da declaração em andamento (ex: int em "int x, y")
    private CType currentFuncReturnType; // tipo de retorno da função sendo visitada
    private int loopDepth = 0;           // contador (não booleano) para suportar loops aninhados

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private void semanticError(int line, String msg) {
        throw new RuntimeException("SEMANTIC ERROR (" + line + "): " + msg);
    }

    // Busca o identificador de dentro para fora na pilha de escopos
    private void checkEntry(Token t) {
        String id = t.getText();
        int currentScope = symbolsTablesStack.size() - 1;
        for (int i = currentScope; i >= 0; i--) {
            SymbolTable st = symbolsTablesStack.get(i);
            if (st.variables.containsKey(id) || st.functions.containsKey(id) || st.structs.containsKey(id)) {
                return;
            }
        }
        semanticError(t.getLine(), "identifier '" + id + "' was not declared.");
    }

    // Mesma busca de checkEntry, mas retorna o tipo da entrada encontrada
    private CType lookupType(Token t) {
        String id = t.getText();
        int currentScope = symbolsTablesStack.size() - 1;
        for (int i = currentScope; i >= 0; i--) {
            SymbolTable st = symbolsTablesStack.get(i);
            if (st.variables.containsKey(id)) return st.variables.get(id).type;
            if (st.functions.containsKey(id)) return st.functions.get(id).returnType;
            if (st.structs.containsKey(id)) return CType.STRUCT_TYPE;
        }
        return null;
    }

    private FuncEntry lookupFunc(String id) {
        int currentScope = symbolsTablesStack.size() - 1;
        for (int i = currentScope; i >= 0; i--) {
            SymbolTable st = symbolsTablesStack.get(i);
            if (st.functions.containsKey(id))
                return st.functions.get(id);
        }
        return null;
    }

    // Registra variável apenas no escopo atual (topo da pilha).
    // Redeclaração no mesmo escopo é erro.
    // Shadowing em escopos externos é permitido.
    private void declareVar(String id, CType type, int line) {
        SymbolTable current = symbolsTablesStack.peek();
        if (current.variables.containsKey(id)) {
            semanticError(line, "variable '" + id + "' already declared at line "
                + current.variables.get(id).lineDeclared + ".");
        }
        VarEntry entry = new VarEntry();
        entry.varId = id;
        entry.type = type;
        entry.lineDeclared = line;
        current.variables.put(id, entry);
    }

    // -------------------------------------------------------------------------
    // Program entry
    // -------------------------------------------------------------------------

    @Override
    public CType visitProgram(CParser.ProgramContext ctx) {
        symbolsTablesStack.push(new SymbolTable()); // escopo global
        visitChildren(ctx);
        return null;
    }

    // -------------------------------------------------------------------------
    // Declarations
    // -------------------------------------------------------------------------

    @Override
    public CType visitDeclaration(CParser.DeclarationContext ctx) {
        // Visita o type_specifier antes para registrar structs definidos inline (ex: struct S { ... } x;)
        visit(ctx.type_specifier());
        currentDeclType = CType.getType(ctx.type_specifier().getStart().getType());
        if (ctx.init_declarator_list() != null) {
            visit(ctx.init_declarator_list());
        }
        return null;
    }   

    // Declarador sem valor inicial: "int x;" ou protótipo "int f(int a);"
    @Override
    public CType visitNon_initialized_declarator(CParser.Non_initialized_declaratorContext ctx) {
        if (ctx.declarator() instanceof CParser.Simple_declaratorContext) {
            CParser.Simple_declaratorContext simple = (CParser.Simple_declaratorContext) ctx.declarator();
            declareVar(simple.IDENTIFIER().getText(), currentDeclType,
                simple.IDENTIFIER().getSymbol().getLine());
        } else if (ctx.declarator() instanceof CParser.Function_declaratorContext) {
            registerFunctionPrototype((CParser.Function_declaratorContext) ctx.declarator(), currentDeclType);
        }
        return null;
    }

    // Declarador com valor inicial: "int x = 5;"
    @Override
    public CType visitInitialized_declarator(CParser.Initialized_declaratorContext ctx) {
        if (ctx.declarator() instanceof CParser.Simple_declaratorContext) {
            CParser.Simple_declaratorContext simple = (CParser.Simple_declaratorContext) ctx.declarator();
            declareVar(simple.IDENTIFIER().getText(), currentDeclType,
                simple.IDENTIFIER().getSymbol().getLine());
        }
        visit(ctx.assignment_expression());
        return null;
    }

    // Registra protótipo de função no escopo global sem sobrescrever definição já existente
    private void registerFunctionPrototype(CParser.Function_declaratorContext funcDecl, CType returnType) {
        String funcName = funcDecl.IDENTIFIER().getText();
        int line = funcDecl.IDENTIFIER().getSymbol().getLine();
        SymbolTable global = symbolsTablesStack.get(0);
        if (global.functions.containsKey(funcName)) return;
        FuncEntry entry = new FuncEntry();
        entry.funcId = funcName;
        entry.returnType = returnType;
        entry.lineDeclared = line;
        if (funcDecl.parameter_list() != null) {
            for (CParser.Parameter_declarationContext param : funcDecl.parameter_list().parameter_declaration()) {
                entry.paramTypes.add(CType.getType(param.type_specifier().getStart().getType()));
            }
        }
        global.functions.put(funcName, entry);
    }

    // -------------------------------------------------------------------------
    // Functions
    // -------------------------------------------------------------------------

    @Override
    public CType visitFunction_definition(CParser.Function_definitionContext ctx) {
        visit(ctx.type_specifier());
        CType returnType = CType.getType(ctx.type_specifier().getStart().getType());

        if (!(ctx.declarator() instanceof CParser.Function_declaratorContext)) {
            semanticError(ctx.getStart().getLine(), "expected function declarator.");
            return null;
        }
        CParser.Function_declaratorContext funcDecl = (CParser.Function_declaratorContext) ctx.declarator();
        String funcName = funcDecl.IDENTIFIER().getText();
        int line = funcDecl.IDENTIFIER().getSymbol().getLine();

        SymbolTable global = symbolsTablesStack.get(0);
        FuncEntry entry;
        if (global.functions.containsKey(funcName)) {
            // Definição após protótipo: reutiliza a entrada já existente
            entry = global.functions.get(funcName);
        } else {
            entry = new FuncEntry();
            entry.funcId = funcName;
            entry.returnType = returnType;
            entry.lineDeclared = line;
            global.functions.put(funcName, entry);
        }

        symbolsTablesStack.push(new SymbolTable()); // escopo da função

        if (funcDecl.parameter_list() != null) {
            entry.paramTypes.clear(); // atualiza parâmetros com os da definição (protótipo pode ter omitido nomes)
            for (CParser.Parameter_declarationContext param : funcDecl.parameter_list().parameter_declaration()) {
                CType paramType = CType.getType(param.type_specifier().getStart().getType());
                entry.paramTypes.add(paramType);
                if (param.IDENTIFIER() != null) {
                    declareVar(param.IDENTIFIER().getText(), paramType,
                        param.IDENTIFIER().getSymbol().getLine());
                }
            }
        }

        // Visita os block_items diretamente para evitar que visitCompound_statement
        // empurre um segundo escopo sobre o escopo da função já criado acima
        CType savedReturnType = currentFuncReturnType;
        currentFuncReturnType = returnType;
        for (CParser.Block_itemContext item : ctx.compound_statement().block_item()) {
            visit(item);
        }
        currentFuncReturnType = savedReturnType;

        symbolsTablesStack.pop();
        return null;
    }

    // -------------------------------------------------------------------------
    // Scopes
    // -------------------------------------------------------------------------

    // Gerencia escopos de blocos aninhados (if, while, blocos avulsos)
    // Não é chamado para o corpo direto de funções (ver visitFunction_definition)
    @Override
    public CType visitCompound_statement(CParser.Compound_statementContext ctx) {
        symbolsTablesStack.push(new SymbolTable());
        visitChildren(ctx);
        symbolsTablesStack.pop();
        return null;
    }

    // -------------------------------------------------------------------------
    // Structs
    // -------------------------------------------------------------------------

    @Override
    public CType visitStruct_specifier(CParser.Struct_specifierContext ctx) {
        if (ctx.L_BRACE() == null) {
            // Referência a struct já declarada (ex: struct Point) — sem registro
            return CType.STRUCT_TYPE;
        }

        String structName = ctx.IDENTIFIER() != null ? ctx.IDENTIFIER().getText() : null;
        int line = ctx.getStart().getLine();

        StructEntry structEntry = new StructEntry();
        structEntry.structId = structName != null ? structName : "<anonymous>";
        structEntry.lineDeclared = line;

        for (CParser.Struct_declarationContext fieldCtx : ctx.struct_declaration()) {
            CType fieldType = CType.getType(fieldCtx.type_specifier().getStart().getType());
            // IDENTIFIER() retorna apenas os tokens filhos diretos da regra (os nomes dos campos),
            // não os identificadores aninhados dentro do type_specifier
            for (org.antlr.v4.runtime.tree.TerminalNode idNode : fieldCtx.IDENTIFIER()) {
                structEntry.fields.put(idNode.getText(), fieldType);
            }
        }

        if (structName != null) {
            SymbolTable current = symbolsTablesStack.peek();
            if (!current.structs.containsKey(structName)) {
                current.structs.put(structName, structEntry);
            }
        }

        return CType.STRUCT_TYPE;
    }

    // -------------------------------------------------------------------------
    // Statements
    // -------------------------------------------------------------------------

    @Override
    public CType visitIteration_statement(CParser.Iteration_statementContext ctx) {
        loopDepth++;
        visitChildren(ctx);
        loopDepth--;
        return null;
    }

    @Override
    public CType visitJump_statement(CParser.Jump_statementContext ctx) {
        int line = ctx.getStart().getLine();
        boolean isOutsideLoop = loopDepth == 0;
        if ((ctx.BREAK() != null || ctx.CONTINUE() != null) && isOutsideLoop) {
            semanticError(line, (ctx.BREAK() != null ? "break" : "continue") + " outside loop.");
        }
        if (ctx.RETURN() != null && ctx.expression() != null) {
            visit(ctx.expression());
        }
        return null;
    }

    // -------------------------------------------------------------------------
    // Expressions
    // -------------------------------------------------------------------------

    // Ponto de verificação de identificadores: todo uso de variável, função ou struct
    // passa por aqui e é validado contra a pilha de escopos
    @Override
    public CType visitPrimary_expression(CParser.Primary_expressionContext ctx) {
        if (ctx.IDENTIFIER() != null) {
            checkEntry(ctx.IDENTIFIER().getSymbol());
            return lookupType(ctx.IDENTIFIER().getSymbol());
        }
        if (ctx.INTEGER_CONSTANT() != null) {
            return CType.INT_TYPE;
        }
        if (ctx.FLOAT_CONSTANT() != null) {
            return CType.FLOAT_TYPE;
        }
        if (ctx.CHAR_CONSTANT() != null) {
            return CType.CHAR_TYPE;
        }
        if (ctx.STRING_LITERAL() != null) {
            stringsTable.add(ctx.STRING_LITERAL().getText());
            return CType.CHAR_TYPE;
        }
        if (ctx.expression() != null) {
            return visit(ctx.expression());
        }
        return null;
    }

    @Override
    public CType visitPostfix_expression(CParser.Postfix_expressionContext ctx) {
        if (ctx.L_PAREN() != null) {
            String funcName = getFuncNameFromPostfix(ctx.postfix_expression());
            if (funcName != null) {
                FuncEntry func = lookupFunc(funcName);
                if (func != null) {
                    int argCount = ctx.argument_expression_list() != null
                        ? ctx.argument_expression_list().assignment_expression().size() : 0;
                    if (argCount != func.paramTypes.size()) {
                        semanticError(ctx.getStart().getLine(),
                            "function '" + funcName + "' expects " + func.paramTypes.size()
                            + " argument(s) but got " + argCount + ".");
                    }
                }
                // Não visita o nome da função como identificador para não disparar
                // checkEntry em funções de biblioteca (ex: printf) que não estão na tabela
            } else {
                visit(ctx.postfix_expression());
            }
            if (ctx.argument_expression_list() != null) {
                visit(ctx.argument_expression_list());
            }
            if (funcName != null) {
                FuncEntry func = lookupFunc(funcName);
                return func != null ? func.returnType : null;
            }
            return null;
        }

        if (ctx.DOT() != null) {
            return visit(ctx.postfix_expression());
        }

        if (ctx.INCREMENT() != null || ctx.DECREMENT() != null) {
            return visit(ctx.postfix_expression());
        }

        if (ctx.primary_expression() != null) {
            return visit(ctx.primary_expression());
        }

        return visitChildren(ctx);
    }

    // Percorre recursivamente o lado esquerdo de uma chamada para extrair o nome da função.
    // Retorna null se o callee não for um identificador simples (ex: ponteiro de função).
    private String getFuncNameFromPostfix(CParser.Postfix_expressionContext ctx) {
        if (ctx == null) return null;
        if (ctx.primary_expression() != null && ctx.primary_expression().IDENTIFIER() != null) {
            return ctx.primary_expression().IDENTIFIER().getText();
        }
        return getFuncNameFromPostfix(ctx.postfix_expression());
    }

    // -------------------------------------------------------------------------
    // Printing
    // -------------------------------------------------------------------------

    // Imprime os escopos que permaneceram na pilha após a análise.
    // Na prática, apenas o escopo global persiste (escopos de função e bloco são desempilhados).
    public void printTables() {
        int depth = 0;
        for (SymbolTable st : symbolsTablesStack) {
            System.out.println("=== Scope " + depth + (depth == 0 ? " (global)" : "") + " ===");
            printFunctions(st);
            printVariables(st);
            printStructs(st);
            depth++;
        }
        if (!stringsTable.isEmpty()) {
            System.out.println("Strings table:");
            int i = 0;
            for (String s : stringsTable) {
                System.out.println("  Entry " + i++ + " -- " + s);
            }
        }
    }

    private void printFunctions(SymbolTable st) {
        if (st.functions.isEmpty()) return;
        System.out.println("Functions:");
        int i = 0;
        for (FuncEntry fe : st.functions.values()) {
            System.out.println("  Entry " + i++ + " -- name: " + fe.funcId
                + ", line: " + fe.lineDeclared
                + ", return: " + fe.returnType
                + ", params: " + fe.paramTypes);
        }
    }

    private void printVariables(SymbolTable st) {
        if (st.variables.isEmpty()) return;
        System.out.println("Variables:");
        int i = 0;
        for (VarEntry ve : st.variables.values()) {
            System.out.println("  Entry " + i++ + " -- name: " + ve.varId
                + ", line: " + ve.lineDeclared
                + ", type: " + ve.type);
        }
    }

    private void printStructs(SymbolTable st) {
        if (st.structs.isEmpty()) return;
        System.out.println("Structs:");
        int i = 0;
        for (StructEntry se : st.structs.values()) {
            System.out.println("  Entry " + i++ + " -- name: " + se.structId
                + ", line: " + se.lineDeclared
                + ", fields: " + se.fields);
        }
    }
}
