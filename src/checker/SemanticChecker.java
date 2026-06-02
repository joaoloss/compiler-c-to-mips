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

// Visitor sobre a parse tree gerada pelo ANTLR que realiza análise semântica.
public class SemanticChecker extends CParserBaseVisitor<SemanticChecker.TypeInfo> {

    // Tipo semântico propagado pelos visitors de expressão.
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

        // Construtor privado para forçar criação por fábricas estáticas.
        private TypeInfo(CType kind, String structName) {
            this.kind = kind;
            this.structName = structName;
        }

        // Fábrica para tipos que não carregam metadado extra.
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

        // Fábrica para structs.
        static TypeInfo struct(String name) {
            return new TypeInfo(CType.STRUCT_TYPE, name);
        }

        // Tipo desconhecido usado como fallback defensivo.
        boolean isUnknown() {
            return kind == null;
        }

        // Verifica se o tipo pode participar das regras aritméticas.
        boolean isArithmetic() {
            return kind != null && kind.isArithmetic();
        }

        // Verifica se o tipo é inteiro para o operador %.
        boolean isInteger() {
            return kind != null && kind.isInteger();
        }

        // Usado para bloquear variáveis void e para validar return em funções void.
        boolean isVoid() {
            return kind == CType.VOID_TYPE;
        }

        // Identifica structs para bloquear operações e resolver campos.
        boolean isStruct() {
            return kind == CType.STRUCT_TYPE;
        }

        // Compara compatibilidade nominal de structs.
        boolean sameStruct(TypeInfo that) {
            if (!this.isStruct() || !that.isStruct()) return false;
            if (this.structName == null || that.structName == null) return true;
            return this.structName.equals(that.structName);
        }

        // Texto usado em mensagens e impressão da tabela.
        @Override
        public String toString() {
            if (isUnknown()) return "unknown";
            if (isStruct() && structName != null) return "struct " + structName;
            return kind.toString();
        }
    }

    // Entrada de variável na tabela de símbolos.
    private static class VarEntry {
        String varId;
        TypeInfo type;
        int lineDeclared;
    }

    // Entrada de função na tabela de símbolos.
    private static class FuncEntry {
        String funcId;
        TypeInfo returnType;
        List<TypeInfo> paramTypes = new ArrayList<>();
        int lineDeclared;
    }

    // Entrada de struct na tabela de símbolos.
    private static class StructEntry {
        String structId;
        Map<String, TypeInfo> fields = new LinkedHashMap<>(); // preserva ordem de declaração
        int lineDeclared;
    }

    // Um escopo léxico completo.
    private static class SymbolTable {
        Map<String, VarEntry> variables = new LinkedHashMap<>();
        Map<String, FuncEntry> functions = new LinkedHashMap<>();
        Map<String, StructEntry> structs = new LinkedHashMap<>();
    }

    // Pilha de escopos.
    private final Stack<SymbolTable> symbolsTablesStack = new Stack<>();

    // Tabela global de literais de string encontrados.
    private final Set<String> stringsTable = new LinkedHashSet<>();

    // Tipo declarado pela declaration atual.
    private TypeInfo currentDeclType;

    // Tipo de retorno da função atualmente visitada.
    private TypeInfo currentFuncReturnType;

    // Profundidade de laços while aninhados.
    private int loopDepth = 0;

    // Profundidade de listas de argumentos de função.
    private int callArgumentDepth = 0;

    // Gera nomes internos para structs anônimas sem tag.
    private int anonymousStructCounter = 0;

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    // Ponto único de emissão de erro semântico.
    private void semanticError(int line, String msg) {
        throw new RuntimeException("SEMANTIC ERROR (" + line + "): " + msg);
    }

    // Erro padrão para operador que combina dois operandos incompatíveis.
    private void typeError(int line, String op, TypeInfo left, TypeInfo right) {
        semanticError(line, "incompatible types for operator '" + op
            + "', LHS is '" + left + "' and RHS is '" + right + "'.");
    }

    // Decide se source pode ser convertido implicitamente para target.
    private boolean canImplicitlyConvert(TypeInfo target, TypeInfo source) {
        if (target == null || source == null) return false;
        if (target.isUnknown() || source.isUnknown()) return true;
        if (target.isArithmetic() && source.isArithmetic()) return true;
        if (target.isVoid() && source.isVoid()) return true;
        return target.sameStruct(source);
    }

    // Wrapper de canImplicitlyConvert que já emite erro com linha e operador.
    private void checkImplicitConversion(int line, String op, TypeInfo target, TypeInfo source) {
        if (!canImplicitlyConvert(target, source)) {
            typeError(line, op, target, source);
        }
    }

    // Verifica se um tipo pode ser usado em contexto condicional.
    // MUDAR nomenclatura
    private void checkScalarCondition(int line, String command, TypeInfo type) {
        if (type == null || type.isUnknown()) return;
        if (!type.isArithmetic()) {
            semanticError(line, "conditional expression in '" + command
                + "' is '" + type + "' instead of 'scalar'.");
        }
    }

    // Calcula o tipo de uma operação que exige dois operandos aritméticos.
    private TypeInfo arithmeticResult(int line, String op, TypeInfo left, TypeInfo right) {
        if (left == null || right == null || !left.isArithmetic() || !right.isArithmetic()) {
            typeError(line, op, left, right);
        }
        return TypeInfo.of(left.kind.usualArithmeticConversion(right.kind));
    }

    // Calcula o tipo de "%".
    private TypeInfo moduloResult(int line, TypeInfo left, TypeInfo right) {
        if (left == null || right == null || !left.isInteger() || !right.isInteger()) {
            typeError(line, "%", left, right);
        }
        return TypeInfo.INT;
    }

    // Calcula o resultado de operadores unários + e -.
    private TypeInfo promotedUnaryResult(int line, String op, TypeInfo type) {
        if (type == null || !type.isArithmetic()) {
            semanticError(line, "incompatible type for operator '" + op
                + "', operand is '" + type + "'.");
        }
        return TypeInfo.of(type.kind.promoteInteger());
    }

    // Extrai o token de operador de uma regra pequena.
    private Token operatorToken(ParserRuleContext ctx) {
        for (int i = 0; i < ctx.getChildCount(); i++) {
            ParseTree child = ctx.getChild(i);
            if (child instanceof TerminalNode) {
                return ((TerminalNode) child).getSymbol();
            }
        }
        return ctx.getStart();
    }

    // Coleta todos os tokens de operadores diretamente filhos de uma expressão.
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

    // Transforma um nó type_specifier da gramática em TypeInfo.
    private TypeInfo typeFromSpecifier(CParser.Type_specifierContext ctx) {
        if (ctx.struct_specifier() != null) {
            return visit(ctx.struct_specifier());
        }
        return TypeInfo.of(CType.getType(ctx.getStart().getType()));
    }

    // Verifica se um identificador existe em algum namespace que aceitamos.
    private void checkEntry(Token t) {
        String id = t.getText();
        if (lookupVar(id) != null || lookupFunc(id) != null || lookupStruct(id) != null) {
            return;
        }
        semanticError(t.getLine(), "identifier '" + id + "' was not declared.");
    }

    // Procura uma variável respeitando escopo léxico.
    private VarEntry lookupVar(String id) {
        int currentScope = symbolsTablesStack.size() - 1;
        for (int i = currentScope; i >= 0; i--) {
            SymbolTable st = symbolsTablesStack.get(i);
            if (st.variables.containsKey(id)) return st.variables.get(id);
        }
        return null;
    }

    // Resolve o tipo de um IDENTIFIER usado como expressão primária.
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

    // Procura função pelo nome.
    private FuncEntry lookupFunc(String id) {
        int currentScope = symbolsTablesStack.size() - 1;
        for (int i = currentScope; i >= 0; i--) {
            SymbolTable st = symbolsTablesStack.get(i);
            if (st.functions.containsKey(id))
                return st.functions.get(id);
        }
        return null;
    }

    // Procura uma struct pelo tag.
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

    // Registra variável no escopo atual.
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

    // Raiz da análise semântica.
    @Override
    public TypeInfo visitProgram(CParser.ProgramContext ctx) {
        symbolsTablesStack.push(new SymbolTable()); // escopo global
        visitChildren(ctx);
        return TypeInfo.VOID;
    }

    // -------------------------------------------------------------------------
    // Declarations
    // -------------------------------------------------------------------------

    // Processa declaration.
    @Override
    public TypeInfo visitDeclaration(CParser.DeclarationContext ctx) {
        currentDeclType = typeFromSpecifier(ctx.type_specifier());
        if (ctx.init_declarator_list() != null) {
            visit(ctx.init_declarator_list());
        }
        return TypeInfo.VOID;
    }

    // Processa declarador sem inicialização.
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

    // Processa declarador com inicialização.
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

    // Registra assinatura de protótipo de função.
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

    // Processa function_definition.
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

        // Visita o corpo usando o mesmo escopo dos parâmetros.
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

    // Processa bloco "{ ... }" que não é o corpo direto de função.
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

    // Processa struct_specifier.
    @Override
    public TypeInfo visitStruct_specifier(CParser.Struct_specifierContext ctx) {
        String structName = ctx.IDENTIFIER() != null ? ctx.IDENTIFIER().getText() : null;
        if (ctx.L_BRACE() == null) {
            // Referência a struct por nome não registra campos.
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

    // Processa selection_statement.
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

    // Processa iteration_statement.
    @Override
    public TypeInfo visitIteration_statement(CParser.Iteration_statementContext ctx) {
        TypeInfo conditionType = visit(ctx.expression());
        checkScalarCondition(ctx.WHILE().getSymbol().getLine(), "while", conditionType);
        loopDepth++;
        visit(ctx.statement());
        loopDepth--;
        return TypeInfo.VOID;
    }

    // Processa jump_statement.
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

    // Processa primary_expression, a folha mais comum das expressões.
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
    public TypeInfo visitPrimary(CParser.PrimaryContext ctx) {
        return visit(ctx.primary_expression());
    }

    @Override
    public TypeInfo visitFunction_call(CParser.Function_callContext ctx) {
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

    @Override
    public TypeInfo visitStruct_field_access(CParser.Struct_field_accessContext ctx) {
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

    @Override
    public TypeInfo visitIncrement(CParser.IncrementContext ctx) {
        TypeInfo targetType = visit(ctx.postfix_expression());
        Token op = ctx.INCREMENT().getSymbol();
        if (!isAssignablePostfix(ctx.postfix_expression())) {
            semanticError(op.getLine(), "operand of '" + op.getText() + "' is not assignable.");
        }
        if (targetType == null || !targetType.isArithmetic()) {
            semanticError(op.getLine(), "incompatible type for operator '" + op.getText()
                + "', operand is '" + targetType + "'.");
        }
        return targetType;
    }

    @Override
    public TypeInfo visitDecrement(CParser.DecrementContext ctx) {
        TypeInfo targetType = visit(ctx.postfix_expression());
        Token op = ctx.DECREMENT().getSymbol();
        if (!isAssignablePostfix(ctx.postfix_expression())) {
            semanticError(op.getLine(), "operand of '" + op.getText() + "' is not assignable.");
        }
        if (targetType == null || !targetType.isArithmetic()) {
            semanticError(op.getLine(), "incompatible type for operator '" + op.getText()
                + "', operand is '" + targetType + "'.");
        }
        return targetType;
    }

    // Processa unary_expression.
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

    // Processa cast_expression.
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

    // Processa multiplicative_expression quando a alternativa é * ou /.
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

    // Processa multiplicative_expression quando a alternativa é %.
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

    // Processa additive_expression.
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

    // Processa relational_expression.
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

    // Processa equality_expression.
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

    // Processa logical_AND_expression.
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

    // Processa logical_OR_expression.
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

    // Processa conditional_expression, incluindo operador ternário.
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

    // Processa assignment_expression.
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

    // Processa expression com operador vírgula.
    @Override
    public TypeInfo visitExpression(CParser.ExpressionContext ctx) {
        TypeInfo result = TypeInfo.VOID;
        for (CParser.Assignment_expressionContext expr : ctx.assignment_expression()) {
            result = visit(expr);
        }
        return result;
    }

    // Verifica se uma unary_expression é lvalue simplificado.
    private boolean isAssignableUnary(CParser.Unary_expressionContext ctx) {
        return ctx != null && ctx.postfix_expression() != null && isAssignablePostfix(ctx.postfix_expression());
    }

    // Verifica se uma postfix_expression é atribuível.
    private boolean isAssignablePostfix(CParser.Postfix_expressionContext ctx) {
        if (ctx == null) return false;
        if (ctx instanceof CParser.PrimaryContext) {
            return isAssignablePrimary(((CParser.PrimaryContext) ctx).primary_expression());
        }
        if (ctx instanceof CParser.Struct_field_accessContext) {
            return isAssignablePostfix(((CParser.Struct_field_accessContext) ctx).postfix_expression());
        }
        return false;
    }

    // Caso base da análise de lvalue.
    private boolean isAssignablePrimary(CParser.Primary_expressionContext ctx) {
        if (ctx.IDENTIFIER() != null) {
            return lookupVar(ctx.IDENTIFIER().getText()) != null;
        }
        return false;
    }

    // Tenta extrair o nome de uma chamada direta.
    private String getFuncNameFromPostfix(CParser.Postfix_expressionContext ctx) {
        if (ctx == null) return null;
        if (ctx instanceof CParser.PrimaryContext) {
            CParser.PrimaryContext primary = (CParser.PrimaryContext) ctx;
            if (primary.primary_expression() != null && primary.primary_expression().IDENTIFIER() != null) {
                return primary.primary_expression().IDENTIFIER().getText();
            }
        }
        return null;
    }

    // -------------------------------------------------------------------------
    // Printing
    // -------------------------------------------------------------------------

    // Imprime as tabelas que continuam na pilha ao fim da análise.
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

    // Imprime a tabela de funções de um escopo.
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

    // Imprime a tabela de variáveis de um escopo.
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

    // Imprime a tabela de structs de um escopo.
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
