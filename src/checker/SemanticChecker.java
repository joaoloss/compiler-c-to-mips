package checker;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Stack;

import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNode;

import parser.CParser;
import parser.CParserBaseVisitor;
import typing.CType;

// Visitor sobre a AST gerada pelo ANTLR que realiza a análise semântica.
// Expressões retornam TypeInfo para preservar o nome de structs além do CType base.
public class SemanticChecker extends CParserBaseVisitor<SemanticChecker.TypeInfo> {

    // Tipo interno usado pelo checker. Structs precisam carregar o tag ("Point")
    // para que p.x possa ser resolvido na tabela de campos.
    static class TypeInfo {
        static final TypeInfo INT = new TypeInfo(CType.INT_TYPE, null);
        static final TypeInfo FLOAT = new TypeInfo(CType.FLOAT_TYPE, null);
        static final TypeInfo DOUBLE = new TypeInfo(CType.DOUBLE_TYPE, null);
        static final TypeInfo CHAR = new TypeInfo(CType.CHAR_TYPE, null);
        static final TypeInfo VOID = new TypeInfo(CType.VOID_TYPE, null);
        static final TypeInfo STRING = new TypeInfo(CType.STRING_TYPE, null);
        static final TypeInfo UNKNOWN = new TypeInfo(null, null);

        final CType kind;
        final String structName;

        private TypeInfo(CType kind, String structName) {
            this.kind = kind;
            this.structName = structName;
        }

        static TypeInfo of(CType kind) {
            if (kind == null) return UNKNOWN;
            switch (kind) {
                case INT_TYPE: return INT;
                case FLOAT_TYPE: return FLOAT;
                case DOUBLE_TYPE: return DOUBLE;
                case CHAR_TYPE: return CHAR;
                case VOID_TYPE: return VOID;
                case STRING_TYPE: return STRING;
                case STRUCT_TYPE: return struct(null);
            }
            return UNKNOWN;
        }

        static TypeInfo struct(String name) {
            return new TypeInfo(CType.STRUCT_TYPE, name);
        }

        boolean isUnknown() {
            return kind == null;
        }

        boolean isArithmetic() {
            return kind != null && kind.isArithmetic();
        }

        boolean isInteger() {
            return kind != null && kind.isInteger();
        }

        boolean isVoid() {
            return kind == CType.VOID_TYPE;
        }

        boolean isStruct() {
            return kind == CType.STRUCT_TYPE;
        }

        boolean sameStruct(TypeInfo that) {
            if (!this.isStruct() || !that.isStruct()) return false;
            if (this.structName == null || that.structName == null) return true;
            return this.structName.equals(that.structName);
        }

        @Override
        public String toString() {
            if (isUnknown()) return "unknown";
            if (isStruct() && structName != null) return "struct " + structName;
            return kind.toString();
        }
    }

    // Entradas da tabela de símbolos
    private static class VarEntry {
        String varId;
        TypeInfo type;
        int lineDeclared;
    }

    private static class FuncEntry {
        String funcId;
        TypeInfo returnType;
        List<TypeInfo> paramTypes = new ArrayList<>();
        int lineDeclared;
    }

    private static class StructEntry {
        String structId;
        Map<String, TypeInfo> fields = new LinkedHashMap<>(); // preserva ordem de declaração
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

    // A tabela de strings é global e acumulativa por questão de simplicidade e eficiência.
    private final Set<String> stringsTable = new LinkedHashSet<>();

    // Propagam contexto entre visitantes que não conseguem passar valores diretamente.
    private TypeInfo currentDeclType;       // tipo da declaração em andamento (ex: int em "int x, y")
    private TypeInfo currentFuncReturnType; // tipo de retorno da função sendo visitada
    private int loopDepth = 0;              // contador para suportar loops aninhados
    private int callArgumentDepth = 0;      // strings literais só são aceitas dentro de argumentos
    private int anonymousStructCounter = 0;

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private void semanticError(int line, String msg) {
        throw new RuntimeException("SEMANTIC ERROR (" + line + "): " + msg);
    }

    private void typeError(int line, String op, TypeInfo left, TypeInfo right) {
        semanticError(line, "incompatible types for operator '" + op
            + "', LHS is '" + left + "' and RHS is '" + right + "'.");
    }

    // Regras adotadas: operações só aceitam tipos aritméticos; atribuição,
    // return e argumentos aceitam qualquer conversão aritmética de C, inclusive narrowing.
    private boolean canImplicitlyConvert(TypeInfo target, TypeInfo source) {
        if (target == null || source == null) return false;
        if (target.isUnknown() || source.isUnknown()) return true;
        if (target.isArithmetic() && source.isArithmetic()) return true;
        if (target.isVoid() && source.isVoid()) return true;
        return target.sameStruct(source);
    }

    private void checkImplicitConversion(int line, String op, TypeInfo target, TypeInfo source) {
        if (!canImplicitlyConvert(target, source)) {
            typeError(line, op, target, source);
        }
    }

    private void checkScalarCondition(int line, String command, TypeInfo type) {
        if (type == null || type.isUnknown()) return;
        if (!type.isArithmetic()) {
            semanticError(line, "conditional expression in '" + command
                + "' is '" + type + "' instead of 'scalar'.");
        }
    }

    private TypeInfo arithmeticResult(int line, String op, TypeInfo left, TypeInfo right) {
        if (left == null || right == null || !left.isArithmetic() || !right.isArithmetic()) {
            typeError(line, op, left, right);
        }
        return TypeInfo.of(left.kind.usualArithmeticConversion(right.kind));
    }

    private TypeInfo moduloResult(int line, TypeInfo left, TypeInfo right) {
        if (left == null || right == null || !left.isInteger() || !right.isInteger()) {
            typeError(line, "%", left, right);
        }
        return TypeInfo.INT;
    }

    private TypeInfo promotedUnaryResult(int line, String op, TypeInfo type) {
        if (type == null || !type.isArithmetic()) {
            semanticError(line, "incompatible type for operator '" + op
                + "', operand is '" + type + "'.");
        }
        return TypeInfo.of(type.kind.promoteInteger());
    }

    private Token operatorToken(ParserRuleContext ctx) {
        for (int i = 0; i < ctx.getChildCount(); i++) {
            ParseTree child = ctx.getChild(i);
            if (child instanceof TerminalNode) {
                return ((TerminalNode) child).getSymbol();
            }
        }
        return ctx.getStart();
    }

    private List<Token> operatorTokens(ParserRuleContext ctx) {
        List<Token> tokens = new ArrayList<>();
        for (int i = 0; i < ctx.getChildCount(); i++) {
            ParseTree child = ctx.getChild(i);
            if (child instanceof TerminalNode) {
                tokens.add(((TerminalNode) child).getSymbol());
            }
        }
        return tokens;
    }

    private TypeInfo typeFromSpecifier(CParser.Type_specifierContext ctx) {
        if (ctx.struct_specifier() != null) {
            return visit(ctx.struct_specifier());
        }
        return TypeInfo.of(CType.getType(ctx.getStart().getType()));
    }

    // Busca o identificador de dentro para fora na pilha de escopos.
    private void checkEntry(Token t) {
        String id = t.getText();
        if (lookupVar(id) != null || lookupFunc(id) != null || lookupStruct(id) != null) {
            return;
        }
        semanticError(t.getLine(), "identifier '" + id + "' was not declared.");
    }

    private VarEntry lookupVar(String id) {
        int currentScope = symbolsTablesStack.size() - 1;
        for (int i = currentScope; i >= 0; i--) {
            SymbolTable st = symbolsTablesStack.get(i);
            if (st.variables.containsKey(id)) return st.variables.get(id);
        }
        return null;
    }

    private TypeInfo lookupType(Token t) {
        String id = t.getText();
        VarEntry var = lookupVar(id);
        if (var != null) return var.type;

        FuncEntry func = lookupFunc(id);
        if (func != null) return func.returnType;

        StructEntry struct = lookupStruct(id);
        if (struct != null) return TypeInfo.struct(struct.structId);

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

    private StructEntry lookupStruct(String id) {
        if (id == null) return null;
        int currentScope = symbolsTablesStack.size() - 1;
        for (int i = currentScope; i >= 0; i--) {
            SymbolTable st = symbolsTablesStack.get(i);
            if (st.structs.containsKey(id))
                return st.structs.get(id);
        }
        return null;
    }

    // Registra variável apenas no escopo atual. Shadowing em escopos externos é permitido.
    private void declareVar(String id, TypeInfo type, int line) {
        SymbolTable current = symbolsTablesStack.peek();
        if (current.variables.containsKey(id)) {
            semanticError(line, "variable '" + id + "' already declared at line "
                + current.variables.get(id).lineDeclared + ".");
        }
        if (type.isVoid()) {
            semanticError(line, "variable '" + id + "' declared with void type.");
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
    public TypeInfo visitProgram(CParser.ProgramContext ctx) {
        symbolsTablesStack.push(new SymbolTable()); // escopo global
        visitChildren(ctx);
        return TypeInfo.VOID;
    }

    // -------------------------------------------------------------------------
    // Declarations
    // -------------------------------------------------------------------------

    @Override
    public TypeInfo visitDeclaration(CParser.DeclarationContext ctx) {
        currentDeclType = typeFromSpecifier(ctx.type_specifier());
        if (ctx.init_declarator_list() != null) {
            visit(ctx.init_declarator_list());
        }
        return TypeInfo.VOID;
    }

    // Declarador sem valor inicial: "int x;" ou protótipo "int f(int a);"
    @Override
    public TypeInfo visitNon_initialized_declarator(CParser.Non_initialized_declaratorContext ctx) {
        if (ctx.declarator() instanceof CParser.Simple_declaratorContext) {
            CParser.Simple_declaratorContext simple = (CParser.Simple_declaratorContext) ctx.declarator();
            declareVar(simple.IDENTIFIER().getText(), currentDeclType,
                simple.IDENTIFIER().getSymbol().getLine());
        } else if (ctx.declarator() instanceof CParser.Function_declaratorContext) {
            registerFunctionPrototype((CParser.Function_declaratorContext) ctx.declarator(), currentDeclType);
        }
        return TypeInfo.VOID;
    }

    // Declarador com valor inicial: "int x = 5;"
    @Override
    public TypeInfo visitInitialized_declarator(CParser.Initialized_declaratorContext ctx) {
        if (ctx.declarator() instanceof CParser.Simple_declaratorContext) {
            CParser.Simple_declaratorContext simple = (CParser.Simple_declaratorContext) ctx.declarator();
            declareVar(simple.IDENTIFIER().getText(), currentDeclType,
                simple.IDENTIFIER().getSymbol().getLine());
            TypeInfo initializerType = visit(ctx.assignment_expression());
            checkImplicitConversion(ctx.getStart().getLine(), "=", currentDeclType, initializerType);
        } else {
            semanticError(ctx.getStart().getLine(), "function declarator cannot be initialized.");
        }
        return TypeInfo.VOID;
    }

    // Registra protótipo de função no escopo global sem sobrescrever definição já existente.
    private void registerFunctionPrototype(CParser.Function_declaratorContext funcDecl, TypeInfo returnType) {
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
                entry.paramTypes.add(typeFromSpecifier(param.type_specifier()));
            }
        }
        global.functions.put(funcName, entry);
    }

    // -------------------------------------------------------------------------
    // Functions
    // -------------------------------------------------------------------------

    @Override
    public TypeInfo visitFunction_definition(CParser.Function_definitionContext ctx) {
        TypeInfo returnType = typeFromSpecifier(ctx.type_specifier());

        if (!(ctx.declarator() instanceof CParser.Function_declaratorContext)) {
            semanticError(ctx.getStart().getLine(), "expected function declarator.");
            return TypeInfo.VOID;
        }
        CParser.Function_declaratorContext funcDecl = (CParser.Function_declaratorContext) ctx.declarator();
        String funcName = funcDecl.IDENTIFIER().getText();
        int line = funcDecl.IDENTIFIER().getSymbol().getLine();

        SymbolTable global = symbolsTablesStack.get(0);
        FuncEntry entry;
        if (global.functions.containsKey(funcName)) {
            // Definição após protótipo: reutiliza a entrada já existente.
            entry = global.functions.get(funcName);
            entry.returnType = returnType;
        } else {
            entry = new FuncEntry();
            entry.funcId = funcName;
            entry.returnType = returnType;
            entry.lineDeclared = line;
            global.functions.put(funcName, entry);
        }

        symbolsTablesStack.push(new SymbolTable()); // escopo da função

        if (funcDecl.parameter_list() != null) {
            entry.paramTypes.clear(); // atualiza parâmetros com os da definição
            for (CParser.Parameter_declarationContext param : funcDecl.parameter_list().parameter_declaration()) {
                TypeInfo paramType = typeFromSpecifier(param.type_specifier());
                entry.paramTypes.add(paramType);
                if (param.IDENTIFIER() != null) {
                    declareVar(param.IDENTIFIER().getText(), paramType,
                        param.IDENTIFIER().getSymbol().getLine());
                }
            }
        }

        // Visita os block_items diretamente para evitar empilhar um segundo escopo
        // sobre o escopo de parâmetros da função.
        TypeInfo savedReturnType = currentFuncReturnType;
        currentFuncReturnType = returnType;
        for (CParser.Block_itemContext item : ctx.compound_statement().block_item()) {
            visit(item);
        }
        currentFuncReturnType = savedReturnType;

        symbolsTablesStack.pop();
        return TypeInfo.VOID;
    }

    // -------------------------------------------------------------------------
    // Scopes
    // -------------------------------------------------------------------------

    // Gerencia escopos de blocos aninhados (if, while, blocos avulsos).
    // Não é chamado para o corpo direto de funções (ver visitFunction_definition).
    @Override
    public TypeInfo visitCompound_statement(CParser.Compound_statementContext ctx) {
        symbolsTablesStack.push(new SymbolTable());
        visitChildren(ctx);
        symbolsTablesStack.pop();
        return TypeInfo.VOID;
    }

    // -------------------------------------------------------------------------
    // Structs
    // -------------------------------------------------------------------------

    @Override
    public TypeInfo visitStruct_specifier(CParser.Struct_specifierContext ctx) {
        String structName = ctx.IDENTIFIER() != null ? ctx.IDENTIFIER().getText() : null;
        if (ctx.L_BRACE() == null) {
            // Referência a struct por nome. Não registramos aqui para preservar
            // declarações avançadas simples como "struct a;" sem campos.
            return TypeInfo.struct(structName);
        }

        if (structName == null) {
            structName = "<anonymous@" + ctx.getStart().getLine() + ":" + (++anonymousStructCounter) + ">";
        }

        int line = ctx.getStart().getLine();
        StructEntry structEntry = new StructEntry();
        structEntry.structId = structName;
        structEntry.lineDeclared = line;

        for (CParser.Struct_declarationContext fieldCtx : ctx.struct_declaration()) {
            TypeInfo fieldType = typeFromSpecifier(fieldCtx.type_specifier());
            // IDENTIFIER() retorna os nomes dos campos declarados nesta linha.
            for (TerminalNode idNode : fieldCtx.IDENTIFIER()) {
                structEntry.fields.put(idNode.getText(), fieldType);
            }
        }

        SymbolTable current = symbolsTablesStack.peek();
        if (!current.structs.containsKey(structName)) {
            current.structs.put(structName, structEntry);
        }

        return TypeInfo.struct(structName);
    }

    // -------------------------------------------------------------------------
    // Statements
    // -------------------------------------------------------------------------

    @Override
    public TypeInfo visitSelection_statement(CParser.Selection_statementContext ctx) {
        TypeInfo conditionType = visit(ctx.expression());
        checkScalarCondition(ctx.IF().getSymbol().getLine(), "if", conditionType);
        visit(ctx.statement(0));
        if (ctx.ELSE() != null) {
            visit(ctx.statement(1));
        }
        return TypeInfo.VOID;
    }

    @Override
    public TypeInfo visitIteration_statement(CParser.Iteration_statementContext ctx) {
        TypeInfo conditionType = visit(ctx.expression());
        checkScalarCondition(ctx.WHILE().getSymbol().getLine(), "while", conditionType);
        loopDepth++;
        visit(ctx.statement());
        loopDepth--;
        return TypeInfo.VOID;
    }

    @Override
    public TypeInfo visitJump_statement(CParser.Jump_statementContext ctx) {
        int line = ctx.getStart().getLine();
        boolean isOutsideLoop = loopDepth == 0;
        if ((ctx.BREAK() != null || ctx.CONTINUE() != null) && isOutsideLoop) {
            semanticError(line, (ctx.BREAK() != null ? "break" : "continue") + " outside loop.");
        }

        if (ctx.RETURN() != null) {
            boolean hasExpression = ctx.expression() != null;
            if (currentFuncReturnType != null && currentFuncReturnType.isVoid()) {
                if (hasExpression) {
                    semanticError(line, "return with a value in void function.");
                }
                return TypeInfo.VOID;
            }
            if (!hasExpression) {
                semanticError(line, "return without a value in non-void function.");
            }
            TypeInfo expressionType = visit(ctx.expression());
            checkImplicitConversion(line, "return", currentFuncReturnType, expressionType);
        }
        return TypeInfo.VOID;
    }

    // -------------------------------------------------------------------------
    // Expressions
    // -------------------------------------------------------------------------

    @Override
    public TypeInfo visitPrimary_expression(CParser.Primary_expressionContext ctx) {
        if (ctx.IDENTIFIER() != null) {
            checkEntry(ctx.IDENTIFIER().getSymbol());
            return lookupType(ctx.IDENTIFIER().getSymbol());
        }
        if (ctx.INTEGER_CONSTANT() != null) {
            return TypeInfo.INT;
        }
        if (ctx.FLOAT_CONSTANT() != null) {
            return TypeInfo.FLOAT;
        }
        if (ctx.CHAR_CONSTANT() != null) {
            return TypeInfo.CHAR;
        }
        if (ctx.STRING_LITERAL() != null) {
            stringsTable.add(ctx.STRING_LITERAL().getText());
            if (callArgumentDepth == 0) {
                semanticError(ctx.STRING_LITERAL().getSymbol().getLine(),
                    "string literal is only allowed as function argument.");
            }
            return TypeInfo.STRING;
        }
        if (ctx.expression() != null) {
            return visit(ctx.expression());
        }
        return TypeInfo.UNKNOWN;
    }

    @Override
    public TypeInfo visitPostfix_expression(CParser.Postfix_expressionContext ctx) {
        if (ctx.L_PAREN() != null) {
            String funcName = getFuncNameFromPostfix(ctx.postfix_expression());
            FuncEntry func = funcName != null ? lookupFunc(funcName) : null;

            int argCount = ctx.argument_expression_list() != null
                ? ctx.argument_expression_list().assignment_expression().size() : 0;
            if (func != null && argCount != func.paramTypes.size()) {
                semanticError(ctx.getStart().getLine(),
                    "function '" + funcName + "' expects " + func.paramTypes.size()
                    + " argument(s) but got " + argCount + ".");
            }

            List<TypeInfo> argTypes = new ArrayList<>();
            if (ctx.argument_expression_list() != null) {
                callArgumentDepth++;
                try {
                    for (CParser.Assignment_expressionContext arg :
                            ctx.argument_expression_list().assignment_expression()) {
                        argTypes.add(visit(arg));
                    }
                } finally {
                    callArgumentDepth--;
                }
            }

            if (func != null) {
                for (int i = 0; i < argTypes.size(); i++) {
                    TypeInfo expected = func.paramTypes.get(i);
                    TypeInfo actual = argTypes.get(i);
                    if (!canImplicitlyConvert(expected, actual)) {
                        semanticError(ctx.getStart().getLine(),
                            "function '" + funcName + "' argument " + (i + 1)
                            + " expects '" + expected + "' but got '" + actual + "'.");
                    }
                }
                return func.returnType;
            }

            if (funcName == null) {
                visit(ctx.postfix_expression());
            }
            // Funções externas não declaradas, como printf, são aceitas sem assinatura.
            return TypeInfo.INT;
        }

        if (ctx.DOT() != null) {
            TypeInfo baseType = visit(ctx.postfix_expression());
            if (baseType == null || !baseType.isStruct()) {
                semanticError(ctx.DOT().getSymbol().getLine(),
                    "operator '.' requires struct operand, got '" + baseType + "'.");
            }

            StructEntry struct = lookupStruct(baseType.structName);
            if (struct == null) {
                semanticError(ctx.DOT().getSymbol().getLine(),
                    "struct '" + baseType + "' has no known fields.");
            }

            String fieldName = ctx.IDENTIFIER().getText();
            if (!struct.fields.containsKey(fieldName)) {
                semanticError(ctx.IDENTIFIER().getSymbol().getLine(),
                    "struct '" + baseType + "' has no field named '" + fieldName + "'.");
            }
            return struct.fields.get(fieldName);
        }

        if (ctx.INCREMENT() != null || ctx.DECREMENT() != null) {
            TypeInfo targetType = visit(ctx.postfix_expression());
            Token op = ctx.INCREMENT() != null ? ctx.INCREMENT().getSymbol() : ctx.DECREMENT().getSymbol();
            if (!isAssignablePostfix(ctx.postfix_expression())) {
                semanticError(op.getLine(), "operand of '" + op.getText() + "' is not assignable.");
            }
            if (targetType == null || !targetType.isArithmetic()) {
                semanticError(op.getLine(), "incompatible type for operator '" + op.getText()
                    + "', operand is '" + targetType + "'.");
            }
            return targetType;
        }

        if (ctx.primary_expression() != null) {
            return visit(ctx.primary_expression());
        }

        return visitChildren(ctx);
    }

    @Override
    public TypeInfo visitUnary_expression(CParser.Unary_expressionContext ctx) {
        if (ctx.postfix_expression() != null) {
            return visit(ctx.postfix_expression());
        }

        if (ctx.INCREMENT() != null || ctx.DECREMENT() != null) {
            TypeInfo targetType = visit(ctx.unary_expression());
            Token op = ctx.INCREMENT() != null ? ctx.INCREMENT().getSymbol() : ctx.DECREMENT().getSymbol();
            if (!isAssignableUnary(ctx.unary_expression())) {
                semanticError(op.getLine(), "operand of '" + op.getText() + "' is not assignable.");
            }
            if (targetType == null || !targetType.isArithmetic()) {
                semanticError(op.getLine(), "incompatible type for operator '" + op.getText()
                    + "', operand is '" + targetType + "'.");
            }
            return targetType;
        }

        TypeInfo operandType = visit(ctx.cast_expression());
        Token op = operatorToken(ctx.unary_operator());
        if (op.getType() == CParser.EXCLAMATION) {
            checkScalarCondition(op.getLine(), "!", operandType);
            return TypeInfo.INT;
        }
        return promotedUnaryResult(op.getLine(), op.getText(), operandType);
    }

    @Override
    public TypeInfo visitCast_expression(CParser.Cast_expressionContext ctx) {
        if (ctx.unary_expression() != null) {
            return visit(ctx.unary_expression());
        }

        TypeInfo targetType = typeFromSpecifier(ctx.type_specifier());
        TypeInfo sourceType = visit(ctx.cast_expression());
        if (targetType.isVoid()) {
            return TypeInfo.VOID;
        }
        if (!targetType.isArithmetic() || sourceType == null || !sourceType.isArithmetic()) {
            typeError(ctx.getStart().getLine(), "cast", targetType, sourceType);
        }
        return targetType;
    }

    @Override
    public TypeInfo visitMultiplicacao_divisao(CParser.Multiplicacao_divisaoContext ctx) {
        TypeInfo result = visit(ctx.cast_expression(0));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.cast_expression().size(); i++) {
            Token op = ops.get(i - 1);
            TypeInfo right = visit(ctx.cast_expression(i));
            result = arithmeticResult(op.getLine(), op.getText(), result, right);
        }
        return result;
    }

    @Override
    public TypeInfo visitModulo(CParser.ModuloContext ctx) {
        TypeInfo result = visit(ctx.cast_expression(0));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.cast_expression().size(); i++) {
            Token op = ops.get(i - 1);
            TypeInfo right = visit(ctx.cast_expression(i));
            result = moduloResult(op.getLine(), result, right);
        }
        return result;
    }

    @Override
    public TypeInfo visitAdditive_expression(CParser.Additive_expressionContext ctx) {
        TypeInfo result = visit(ctx.multiplicative_expression(0));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.multiplicative_expression().size(); i++) {
            Token op = ops.get(i - 1);
            TypeInfo right = visit(ctx.multiplicative_expression(i));
            result = arithmeticResult(op.getLine(), op.getText(), result, right);
        }
        return result;
    }

    @Override
    public TypeInfo visitRelational_expression(CParser.Relational_expressionContext ctx) {
        TypeInfo result = visit(ctx.additive_expression(0));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.additive_expression().size(); i++) {
            Token op = ops.get(i - 1);
            TypeInfo right = visit(ctx.additive_expression(i));
            arithmeticResult(op.getLine(), op.getText(), result, right);
            result = TypeInfo.INT;
        }
        return result;
    }

    @Override
    public TypeInfo visitEquality_expression(CParser.Equality_expressionContext ctx) {
        TypeInfo result = visit(ctx.relational_expression(0));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.relational_expression().size(); i++) {
            Token op = ops.get(i - 1);
            TypeInfo right = visit(ctx.relational_expression(i));
            arithmeticResult(op.getLine(), op.getText(), result, right);
            result = TypeInfo.INT;
        }
        return result;
    }

    @Override
    public TypeInfo visitLogical_AND_expression(CParser.Logical_AND_expressionContext ctx) {
        TypeInfo result = visit(ctx.equality_expression(0));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.equality_expression().size(); i++) {
            Token op = ops.get(i - 1);
            TypeInfo right = visit(ctx.equality_expression(i));
            if (!result.isArithmetic() || !right.isArithmetic()) {
                typeError(op.getLine(), op.getText(), result, right);
            }
            result = TypeInfo.INT;
        }
        return result;
    }

    @Override
    public TypeInfo visitLogical_OR_expression(CParser.Logical_OR_expressionContext ctx) {
        TypeInfo result = visit(ctx.logical_AND_expression(0));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.logical_AND_expression().size(); i++) {
            Token op = ops.get(i - 1);
            TypeInfo right = visit(ctx.logical_AND_expression(i));
            if (!result.isArithmetic() || !right.isArithmetic()) {
                typeError(op.getLine(), op.getText(), result, right);
            }
            result = TypeInfo.INT;
        }
        return result;
    }

    @Override
    public TypeInfo visitConditional_expression(CParser.Conditional_expressionContext ctx) {
        TypeInfo conditionType = visit(ctx.logical_OR_expression());
        if (ctx.QUESTION() == null) {
            return conditionType;
        }

        checkScalarCondition(ctx.QUESTION().getSymbol().getLine(), "?:", conditionType);
        TypeInfo trueType = visit(ctx.expression());
        TypeInfo falseType = visit(ctx.conditional_expression());
        if (trueType.isArithmetic() && falseType.isArithmetic()) {
            return TypeInfo.of(trueType.kind.usualArithmeticConversion(falseType.kind));
        }
        if (trueType.sameStruct(falseType)) {
            return trueType;
        }
        typeError(ctx.QUESTION().getSymbol().getLine(), "?:", trueType, falseType);
        return TypeInfo.UNKNOWN;
    }

    @Override
    public TypeInfo visitAssignment_expression(CParser.Assignment_expressionContext ctx) {
        if (ctx.conditional_expression() != null) {
            return visit(ctx.conditional_expression());
        }

        TypeInfo leftType = visit(ctx.unary_expression());
        if (!isAssignableUnary(ctx.unary_expression())) {
            semanticError(ctx.assignment_operator().getStart().getLine(),
                "left side of assignment is not assignable.");
        }

        TypeInfo rightType = visit(ctx.assignment_expression());
        Token op = operatorToken(ctx.assignment_operator());
        switch (op.getType()) {
            case CParser.ASSIGN:
                checkImplicitConversion(op.getLine(), op.getText(), leftType, rightType);
                break;
            case CParser.ADD_ASSIGN:
                checkImplicitConversion(op.getLine(), op.getText(), leftType,
                    arithmeticResult(op.getLine(), "+", leftType, rightType));
                break;
            case CParser.SUB_ASSIGN:
                checkImplicitConversion(op.getLine(), op.getText(), leftType,
                    arithmeticResult(op.getLine(), "-", leftType, rightType));
                break;
            case CParser.MUL_ASSIGN:
                checkImplicitConversion(op.getLine(), op.getText(), leftType,
                    arithmeticResult(op.getLine(), "*", leftType, rightType));
                break;
            case CParser.DIV_ASSIGN:
                checkImplicitConversion(op.getLine(), op.getText(), leftType,
                    arithmeticResult(op.getLine(), "/", leftType, rightType));
                break;
            case CParser.MOD_ASSIGN:
                checkImplicitConversion(op.getLine(), op.getText(), leftType,
                    moduloResult(op.getLine(), leftType, rightType));
                break;
            default:
                semanticError(op.getLine(), "unsupported assignment operator '" + op.getText() + "'.");
        }
        return leftType;
    }

    @Override
    public TypeInfo visitExpression(CParser.ExpressionContext ctx) {
        TypeInfo result = TypeInfo.VOID;
        for (CParser.Assignment_expressionContext expr : ctx.assignment_expression()) {
            result = visit(expr);
        }
        return result;
    }

    private boolean isAssignableUnary(CParser.Unary_expressionContext ctx) {
        return ctx != null && ctx.postfix_expression() != null && isAssignablePostfix(ctx.postfix_expression());
    }

    private boolean isAssignablePostfix(CParser.Postfix_expressionContext ctx) {
        if (ctx == null) return false;
        if (ctx.primary_expression() != null) {
            return isAssignablePrimary(ctx.primary_expression());
        }
        if (ctx.DOT() != null) {
            return isAssignablePostfix(ctx.postfix_expression());
        }
        return false;
    }

    private boolean isAssignablePrimary(CParser.Primary_expressionContext ctx) {
        if (ctx.IDENTIFIER() != null) {
            return lookupVar(ctx.IDENTIFIER().getText()) != null;
        }
        return false;
    }

    // Extrai o nome apenas de chamadas diretas "f(...)". Acesso por campo ou
    // resultados de outras expressões não são tratados como função declarada.
    private String getFuncNameFromPostfix(CParser.Postfix_expressionContext ctx) {
        if (ctx == null) return null;
        if (ctx.primary_expression() != null && ctx.primary_expression().IDENTIFIER() != null) {
            return ctx.primary_expression().IDENTIFIER().getText();
        }
        if (ctx.DOT() != null || ctx.INCREMENT() != null || ctx.DECREMENT() != null || ctx.L_PAREN() != null) {
            return null;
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
