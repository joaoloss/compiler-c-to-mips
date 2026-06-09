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

import ast.*;
import parser.CParser;
import parser.CParserBaseVisitor;
import typing.CType;
import typing.TypeInfo;

// Visitor que realiza análise semântica e constrói a AST tipada.
public class SemanticChecker extends CParserBaseVisitor<ASTNode> {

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
        Map<String, TypeInfo> fields = new LinkedHashMap<>();
        int lineDeclared;
    }

    // Um escopo léxico completo.
    private static class SymbolTable {
        Map<String, VarEntry> variables = new LinkedHashMap<>();
        Map<String, FuncEntry> functions = new LinkedHashMap<>();
        Map<String, StructEntry> structs = new LinkedHashMap<>();
    }

    private final Stack<SymbolTable> symbolsTablesStack = new Stack<>();
    private final Set<String> stringsTable = new LinkedHashSet<>();

    private TypeInfo currentDeclType;
    private TypeInfo currentFuncReturnType;
    private StructDeclarationNode pendingStructDeclaration;
    private ProgramNode ast;
    private int loopDepth = 0;
    private int callArgumentDepth = 0;
    private int anonymousStructCounter = 0;

    // Retorna a AST construída após uma visita bem-sucedida.
    public ProgramNode getAst() {
        return ast;
    }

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

    // Insere um nó de conversão implícita quando o tipo alvo muda.
    private ExpressionNode implicitCastIfNeeded(TypeInfo target, ExpressionNode source) {
        if (source == null || target == null || target.sameType(source.getType())) {
            return source;
        }
        return new ImplicitCastNode(source.getLine(), target, source);
    }

    // Valida e insere conversão implícita para atribuição, return e argumento.
    private ExpressionNode checkedImplicitCast(int line, String op, TypeInfo target, ExpressionNode source) {
        TypeInfo sourceType = typeOf(source);
        checkImplicitConversion(line, op, target, sourceType);
        return implicitCastIfNeeded(target, source);
    }

    // Verifica se um tipo pode ser usado em contexto condicional.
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

    // Obtém o tipo de uma expressão já construída.
    private TypeInfo typeOf(ExpressionNode node) {
        return node == null ? TypeInfo.UNKNOWN : node.getType();
    }

    // Cast seguro para o retorno dos visitors de expressão.
    private ExpressionNode asExpression(ASTNode node) {
        return (ExpressionNode) node;
    }

    // Cast seguro para o retorno dos visitors de statement.
    private StatementNode asStatement(ASTNode node) {
        return (StatementNode) node;
    }

    // Transforma type_specifier em TypeInfo e registra structs quando necessário.
    private TypeInfo typeFromSpecifier(CParser.Type_specifierContext ctx) {
        return typeFromSpecifier(ctx, true);
    }

    // Versão interna que permite evitar exposição de StructDeclarationNode.
    private TypeInfo typeFromSpecifier(CParser.Type_specifierContext ctx, boolean exposeStructNode) {
        if (ctx.struct_specifier() != null) {
            return typeFromStructSpecifier(ctx.struct_specifier(), exposeStructNode);
        }
        return TypeInfo.of(CType.getType(ctx.getStart().getType()));
    }

    // Registra ou referencia uma struct e retorna seu TypeInfo nominal.
    private TypeInfo typeFromStructSpecifier(CParser.Struct_specifierContext ctx, boolean exposeStructNode) {
        String structName = ctx.IDENTIFIER() != null ? ctx.IDENTIFIER().getText() : null;
        if (ctx.L_BRACE() == null) {
            return TypeInfo.struct(structName);
        }

        if (structName == null) {
            structName = "<anonymous@" + ctx.getStart().getLine() + ":" + (++anonymousStructCounter) + ">";
        }

        StructEntry structEntry = new StructEntry();
        structEntry.structId = structName;
        structEntry.lineDeclared = ctx.getStart().getLine();
        List<StructFieldNode> astFields = new ArrayList<>();

        for (CParser.Struct_declarationContext fieldCtx : ctx.struct_declaration()) {
            TypeInfo fieldType = typeFromSpecifier(fieldCtx.type_specifier(), false);
            for (TerminalNode idNode : fieldCtx.IDENTIFIER()) {
                structEntry.fields.put(idNode.getText(), fieldType);
                astFields.add(new StructFieldNode(idNode.getSymbol().getLine(), idNode.getText(), fieldType));
            }
        }

        SymbolTable current = symbolsTablesStack.peek();
        if (!current.structs.containsKey(structName)) {
            current.structs.put(structName, structEntry);
        }

        if (exposeStructNode) {
            pendingStructDeclaration = new StructDeclarationNode(ctx.getStart().getLine(), structName, astFields);
        }
        return TypeInfo.struct(structName);
    }

    // Verifica se um identificador existe em algum namespace aceito.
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
            if (st.functions.containsKey(id)) return st.functions.get(id);
        }
        return null;
    }

    // Procura uma struct pelo tag.
    private StructEntry lookupStruct(String id) {
        if (id == null) return null;
        int currentScope = symbolsTablesStack.size() - 1;
        for (int i = currentScope; i >= 0; i--) {
            SymbolTable st = symbolsTablesStack.get(i);
            if (st.structs.containsKey(id)) return st.structs.get(id);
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

    // Cria o nó binário adequado para um operador.
    private ExpressionNode binaryNode(Token op, TypeInfo type, ExpressionNode left, ExpressionNode right) {
        switch (op.getType()) {
            case CParser.PLUS: return new AddNode(op.getLine(), type, left, right);
            case CParser.MINUS: return new SubNode(op.getLine(), type, left, right);
            case CParser.MULTIPLY: return new MulNode(op.getLine(), type, left, right);
            case CParser.DIV: return new DivNode(op.getLine(), type, left, right);
            case CParser.MOD: return new ModNode(op.getLine(), type, left, right);
            case CParser.LT: return new LtNode(op.getLine(), type, left, right);
            case CParser.GT: return new GtNode(op.getLine(), type, left, right);
            case CParser.LE: return new LeNode(op.getLine(), type, left, right);
            case CParser.GE: return new GeNode(op.getLine(), type, left, right);
            case CParser.EQ: return new EqNode(op.getLine(), type, left, right);
            case CParser.NE: return new NeNode(op.getLine(), type, left, right);
            case CParser.AND: return new LogicalAndNode(op.getLine(), left, right);
            case CParser.OR: return new LogicalOrNode(op.getLine(), left, right);
            default:
                semanticError(op.getLine(), "unsupported binary operator '" + op.getText() + "'.");
                return left;
        }
    }

    // Extrai parâmetros formais e registra nomes quando há corpo de função.
    private List<ParameterNode> buildParameters(CParser.Parameter_listContext ctx, boolean declareNames, FuncEntry entry) {
        List<ParameterNode> params = new ArrayList<>();
        if (ctx == null) return params;
        for (CParser.Parameter_declarationContext param : ctx.parameter_declaration()) {
            TypeInfo paramType = typeFromSpecifier(param.type_specifier(), false);
            String paramName = param.IDENTIFIER() != null ? param.IDENTIFIER().getText() : null;
            int line = param.getStart().getLine();
            params.add(new ParameterNode(line, paramName, paramType));
            entry.paramTypes.add(paramType);
            if (declareNames && param.IDENTIFIER() != null) {
                declareVar(paramName, paramType, param.IDENTIFIER().getSymbol().getLine());
            }
        }
        return params;
    }

    // -------------------------------------------------------------------------
    // Program entry
    // -------------------------------------------------------------------------

    // Raiz da análise semântica e da AST.
    @Override
    public ASTNode visitProgram(CParser.ProgramContext ctx) {
        symbolsTablesStack.push(new SymbolTable());
        List<ASTNode> declarations = new ArrayList<>();
        for (CParser.External_declarationContext external : ctx.translation_unit().external_declaration()) {
            ASTNode node = visit(external);
            if (node != null) declarations.add(node);
        }
        ast = new ProgramNode(ctx.getStart().getLine(), declarations);
        return ast;
    }

    // Processa external_declaration.
    @Override
    public ASTNode visitExternal_declaration(CParser.External_declarationContext ctx) {
        if (ctx.function_definition() != null) return visit(ctx.function_definition());
        return visit(ctx.declaration());
    }

    // -------------------------------------------------------------------------
    // Declarations
    // -------------------------------------------------------------------------

    // Processa declaration.
    @Override
    public ASTNode visitDeclaration(CParser.DeclarationContext ctx) {
        pendingStructDeclaration = null;
        currentDeclType = typeFromSpecifier(ctx.type_specifier());

        List<DeclarationNode> declarations = new ArrayList<>();
        if (pendingStructDeclaration != null) {
            declarations.add(pendingStructDeclaration);
            pendingStructDeclaration = null;
        }

        if (ctx.init_declarator_list() != null) {
            for (CParser.Init_declaratorContext init : ctx.init_declarator_list().init_declarator()) {
                ASTNode node = visit(init);
                if (node instanceof DeclarationListNode) {
                    declarations.addAll(((DeclarationListNode) node).getDeclarations());
                } else if (node instanceof DeclarationNode) {
                    declarations.add((DeclarationNode) node);
                }
            }
        }

        if (declarations.size() == 1) return declarations.get(0);
        return new DeclarationListNode(ctx.getStart().getLine(), declarations);
    }

    // Processa declarador sem inicialização.
    @Override
    public ASTNode visitNon_initialized_declarator(CParser.Non_initialized_declaratorContext ctx) {
        if (ctx.declarator() instanceof CParser.Simple_declaratorContext) {
            CParser.Simple_declaratorContext simple = (CParser.Simple_declaratorContext) ctx.declarator();
            String name = simple.IDENTIFIER().getText();
            int line = simple.IDENTIFIER().getSymbol().getLine();
            declareVar(name, currentDeclType, line);
            return new VariableDeclarationNode(line, name, currentDeclType, null);
        }
        if (ctx.declarator() instanceof CParser.Function_declaratorContext) {
            return registerFunctionPrototype((CParser.Function_declaratorContext) ctx.declarator(), currentDeclType);
        }
        return null;
    }

    // Processa declarador com inicialização.
    @Override
    public ASTNode visitInitialized_declarator(CParser.Initialized_declaratorContext ctx) {
        if (!(ctx.declarator() instanceof CParser.Simple_declaratorContext)) {
            semanticError(ctx.getStart().getLine(), "function declarator cannot be initialized.");
        }

        CParser.Simple_declaratorContext simple = (CParser.Simple_declaratorContext) ctx.declarator();
        String name = simple.IDENTIFIER().getText();
        int line = simple.IDENTIFIER().getSymbol().getLine();
        declareVar(name, currentDeclType, line);

        ExpressionNode initializer = asExpression(visit(ctx.assignment_expression()));
        initializer = checkedImplicitCast(ctx.getStart().getLine(), "=", currentDeclType, initializer);
        return new VariableDeclarationNode(line, name, currentDeclType, initializer);
    }

    // Registra assinatura de protótipo de função.
    private FunctionPrototypeNode registerFunctionPrototype(CParser.Function_declaratorContext funcDecl, TypeInfo returnType) {
        String funcName = funcDecl.IDENTIFIER().getText();
        int line = funcDecl.IDENTIFIER().getSymbol().getLine();
        SymbolTable global = symbolsTablesStack.get(0);

        FuncEntry entry = global.functions.get(funcName);
        if (entry == null) {
            entry = new FuncEntry();
            entry.funcId = funcName;
            entry.returnType = returnType;
            entry.lineDeclared = line;
            global.functions.put(funcName, entry);
        }

        entry.paramTypes.clear();
        List<ParameterNode> params = buildParameters(funcDecl.parameter_list(), false, entry);
        return new FunctionPrototypeNode(line, funcName, returnType, params);
    }

    // -------------------------------------------------------------------------
    // Functions
    // -------------------------------------------------------------------------

    // Processa function_definition.
    @Override
    public ASTNode visitFunction_definition(CParser.Function_definitionContext ctx) {
        pendingStructDeclaration = null;
        TypeInfo returnType = typeFromSpecifier(ctx.type_specifier(), false);

        if (!(ctx.declarator() instanceof CParser.Function_declaratorContext)) {
            semanticError(ctx.getStart().getLine(), "expected function declarator.");
        }
        CParser.Function_declaratorContext funcDecl = (CParser.Function_declaratorContext) ctx.declarator();
        String funcName = funcDecl.IDENTIFIER().getText();
        int line = funcDecl.IDENTIFIER().getSymbol().getLine();

        SymbolTable global = symbolsTablesStack.get(0);
        FuncEntry entry = global.functions.get(funcName);
        if (entry == null) {
            entry = new FuncEntry();
            entry.funcId = funcName;
            entry.lineDeclared = line;
            global.functions.put(funcName, entry);
        }
        entry.returnType = returnType;
        entry.paramTypes.clear();

        symbolsTablesStack.push(new SymbolTable());
        List<ParameterNode> params = buildParameters(funcDecl.parameter_list(), true, entry);

        TypeInfo savedReturnType = currentFuncReturnType;
        currentFuncReturnType = returnType;
        BlockNode body = buildBlock(ctx.compound_statement());
        currentFuncReturnType = savedReturnType;

        symbolsTablesStack.pop();
        return new FunctionDefinitionNode(line, funcName, returnType, params, body);
    }

    // -------------------------------------------------------------------------
    // Scopes
    // -------------------------------------------------------------------------

    // Processa bloco "{ ... }" que não é o corpo direto de função.
    @Override
    public ASTNode visitCompound_statement(CParser.Compound_statementContext ctx) {
        symbolsTablesStack.push(new SymbolTable());
        BlockNode block = buildBlock(ctx);
        symbolsTablesStack.pop();
        return block;
    }

    // Constrói um bloco no escopo já ativo.
    private BlockNode buildBlock(CParser.Compound_statementContext ctx) {
        List<ASTNode> items = new ArrayList<>();
        for (CParser.Block_itemContext item : ctx.block_item()) {
            ASTNode node = visit(item);
            if (node != null) items.add(node);
        }
        return new BlockNode(ctx.getStart().getLine(), items);
    }

    // Processa block_item.
    @Override
    public ASTNode visitBlock_item(CParser.Block_itemContext ctx) {
        if (ctx.declaration() != null) return visit(ctx.declaration());
        return visit(ctx.statement());
    }

    // Processa statement.
    @Override
    public ASTNode visitStatement(CParser.StatementContext ctx) {
        if (ctx.compound_statement() != null) return visit(ctx.compound_statement());
        if (ctx.expression_statement() != null) return visit(ctx.expression_statement());
        if (ctx.selection_statement() != null) return visit(ctx.selection_statement());
        if (ctx.iteration_statement() != null) return visit(ctx.iteration_statement());
        return visit(ctx.jump_statement());
    }

    // -------------------------------------------------------------------------
    // Structs
    // -------------------------------------------------------------------------

    // Processa struct_specifier quando visitado diretamente.
    @Override
    public ASTNode visitStruct_specifier(CParser.Struct_specifierContext ctx) {
        pendingStructDeclaration = null;
        typeFromStructSpecifier(ctx, true);
        return pendingStructDeclaration;
    }

    // -------------------------------------------------------------------------
    // Statements
    // -------------------------------------------------------------------------

    // Processa expression_statement.
    @Override
    public ASTNode visitExpression_statement(CParser.Expression_statementContext ctx) {
        ExpressionNode expression = ctx.expression() != null ? asExpression(visit(ctx.expression())) : null;
        return new ExpressionStatementNode(ctx.getStart().getLine(), expression);
    }

    // Processa selection_statement.
    @Override
    public ASTNode visitSelection_statement(CParser.Selection_statementContext ctx) {
        ExpressionNode condition = asExpression(visit(ctx.expression()));
        checkScalarCondition(ctx.IF().getSymbol().getLine(), "if", condition.getType());
        StatementNode thenBranch = asStatement(visit(ctx.statement(0)));
        StatementNode elseBranch = ctx.ELSE() != null ? asStatement(visit(ctx.statement(1))) : null;
        return new IfNode(ctx.IF().getSymbol().getLine(), condition, thenBranch, elseBranch);
    }

    // Processa iteration_statement.
    @Override
    public ASTNode visitIteration_statement(CParser.Iteration_statementContext ctx) {
        ExpressionNode condition = asExpression(visit(ctx.expression()));
        checkScalarCondition(ctx.WHILE().getSymbol().getLine(), "while", condition.getType());
        loopDepth++;
        StatementNode body = asStatement(visit(ctx.statement()));
        loopDepth--;
        return new WhileNode(ctx.WHILE().getSymbol().getLine(), condition, body);
    }

    // Processa jump_statement.
    @Override
    public ASTNode visitJump_statement(CParser.Jump_statementContext ctx) {
        int line = ctx.getStart().getLine();
        boolean isOutsideLoop = loopDepth == 0;
        if ((ctx.BREAK() != null || ctx.CONTINUE() != null) && isOutsideLoop) {
            semanticError(line, (ctx.BREAK() != null ? "break" : "continue") + " outside loop.");
        }

        if (ctx.BREAK() != null) return new BreakNode(line);
        if (ctx.CONTINUE() != null) return new ContinueNode(line);

        ExpressionNode expression = null;
        boolean hasExpression = ctx.expression() != null;
        if (currentFuncReturnType != null && currentFuncReturnType.isVoid()) {
            if (hasExpression) {
                semanticError(line, "return with a value in void function.");
            }
            return new ReturnNode(line, null);
        }
        if (!hasExpression) {
            semanticError(line, "return without a value in non-void function.");
        }
        expression = asExpression(visit(ctx.expression()));
        expression = checkedImplicitCast(line, "return", currentFuncReturnType, expression);
        return new ReturnNode(line, expression);
    }

    // -------------------------------------------------------------------------
    // Expressions
    // -------------------------------------------------------------------------

    // Processa primary_expression, a folha mais comum das expressões.
    @Override
    public ASTNode visitPrimary_expression(CParser.Primary_expressionContext ctx) {
        if (ctx.IDENTIFIER() != null) {
            checkEntry(ctx.IDENTIFIER().getSymbol());
            return new VariableExpressionNode(ctx.IDENTIFIER().getSymbol().getLine(),
                ctx.IDENTIFIER().getText(), lookupType(ctx.IDENTIFIER().getSymbol()));
        }
        if (ctx.INTEGER_CONSTANT() != null) {
            return new IntegerLiteralNode(ctx.INTEGER_CONSTANT().getSymbol().getLine(),
                ctx.INTEGER_CONSTANT().getText());
        }
        if (ctx.FLOAT_CONSTANT() != null) {
            return new FloatLiteralNode(ctx.FLOAT_CONSTANT().getSymbol().getLine(),
                ctx.FLOAT_CONSTANT().getText());
        }
        if (ctx.CHAR_CONSTANT() != null) {
            return new CharLiteralNode(ctx.CHAR_CONSTANT().getSymbol().getLine(),
                ctx.CHAR_CONSTANT().getText());
        }
        if (ctx.STRING_LITERAL() != null) {
            stringsTable.add(ctx.STRING_LITERAL().getText());
            if (callArgumentDepth == 0) {
                semanticError(ctx.STRING_LITERAL().getSymbol().getLine(),
                    "string literal is only allowed as function argument.");
            }
            return new StringLiteralNode(ctx.STRING_LITERAL().getSymbol().getLine(),
                ctx.STRING_LITERAL().getText());
        }
        if (ctx.expression() != null) {
            return visit(ctx.expression());
        }
        return null;
    }

    // Processa postfix_expression primária.
    @Override
    public ASTNode visitPrimary(CParser.PrimaryContext ctx) {
        return visit(ctx.primary_expression());
    }

    // Processa chamada de função.
    @Override
    public ASTNode visitFunction_call(CParser.Function_callContext ctx) {
        String funcName = getFuncNameFromPostfix(ctx.postfix_expression());
        FuncEntry func = funcName != null ? lookupFunc(funcName) : null;

        int argCount = ctx.argument_expression_list() != null
            ? ctx.argument_expression_list().assignment_expression().size() : 0;
        if (func != null && argCount != func.paramTypes.size()) {
            semanticError(ctx.getStart().getLine(),
                "function '" + funcName + "' expects " + func.paramTypes.size()
                + " argument(s) but got " + argCount + ".");
        }

        ExpressionNode callee;
        if (funcName != null) {
            TypeInfo calleeType = func != null ? func.returnType : TypeInfo.INT;
            callee = new VariableExpressionNode(ctx.getStart().getLine(), funcName, calleeType);
        } else {
            callee = asExpression(visit(ctx.postfix_expression()));
        }

        List<ExpressionNode> args = new ArrayList<>();
        if (ctx.argument_expression_list() != null) {
            callArgumentDepth++;
            try {
                for (CParser.Assignment_expressionContext arg :
                        ctx.argument_expression_list().assignment_expression()) {
                    args.add(asExpression(visit(arg)));
                }
            } finally {
                callArgumentDepth--;
            }
        }

        TypeInfo returnType = TypeInfo.INT;
        if (func != null) {
            returnType = func.returnType;
            for (int i = 0; i < args.size(); i++) {
                TypeInfo expected = func.paramTypes.get(i);
                ExpressionNode actual = args.get(i);
                if (!canImplicitlyConvert(expected, actual.getType())) {
                    semanticError(ctx.getStart().getLine(),
                        "function '" + funcName + "' argument " + (i + 1)
                        + " expects '" + expected + "' but got '" + actual.getType() + "'.");
                }
                args.set(i, implicitCastIfNeeded(expected, actual));
            }
        }

        return new FunctionCallNode(ctx.getStart().getLine(), funcName, callee, args, returnType);
    }

    // Processa acesso a campo de struct.
    @Override
    public ASTNode visitStruct_field_access(CParser.Struct_field_accessContext ctx) {
        ExpressionNode base = asExpression(visit(ctx.postfix_expression()));
        TypeInfo baseType = base.getType();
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
        return new StructFieldAccessNode(ctx.DOT().getSymbol().getLine(),
            base, fieldName, struct.fields.get(fieldName));
    }

    // Processa pós-incremento.
    @Override
    public ASTNode visitIncrement(CParser.IncrementContext ctx) {
        ExpressionNode target = asExpression(visit(ctx.postfix_expression()));
        Token op = ctx.INCREMENT().getSymbol();
        if (!isAssignablePostfix(ctx.postfix_expression())) {
            semanticError(op.getLine(), "operand of '" + op.getText() + "' is not assignable.");
        }
        if (!target.getType().isArithmetic()) {
            semanticError(op.getLine(), "incompatible type for operator '" + op.getText()
                + "', operand is '" + target.getType() + "'.");
        }
        return new PostfixIncrementNode(op.getLine(), target.getType(), target);
    }

    // Processa pós-decremento.
    @Override
    public ASTNode visitDecrement(CParser.DecrementContext ctx) {
        ExpressionNode target = asExpression(visit(ctx.postfix_expression()));
        Token op = ctx.DECREMENT().getSymbol();
        if (!isAssignablePostfix(ctx.postfix_expression())) {
            semanticError(op.getLine(), "operand of '" + op.getText() + "' is not assignable.");
        }
        if (!target.getType().isArithmetic()) {
            semanticError(op.getLine(), "incompatible type for operator '" + op.getText()
                + "', operand is '" + target.getType() + "'.");
        }
        return new PostfixDecrementNode(op.getLine(), target.getType(), target);
    }

    // Processa unary_expression.
    @Override
    public ASTNode visitUnary_expression(CParser.Unary_expressionContext ctx) {
        if (ctx.postfix_expression() != null) {
            return visit(ctx.postfix_expression());
        }

        if (ctx.INCREMENT() != null || ctx.DECREMENT() != null) {
            ExpressionNode target = asExpression(visit(ctx.unary_expression()));
            Token op = ctx.INCREMENT() != null ? ctx.INCREMENT().getSymbol() : ctx.DECREMENT().getSymbol();
            if (!isAssignableUnary(ctx.unary_expression())) {
                semanticError(op.getLine(), "operand of '" + op.getText() + "' is not assignable.");
            }
            if (!target.getType().isArithmetic()) {
                semanticError(op.getLine(), "incompatible type for operator '" + op.getText()
                    + "', operand is '" + target.getType() + "'.");
            }
            if (ctx.INCREMENT() != null) {
                return new PrefixIncrementNode(op.getLine(), target.getType(), target);
            }
            return new PrefixDecrementNode(op.getLine(), target.getType(), target);
        }

        ExpressionNode operand = asExpression(visit(ctx.cast_expression()));
        Token op = operatorToken(ctx.unary_operator());
        if (op.getType() == CParser.EXCLAMATION) {
            checkScalarCondition(op.getLine(), "!", operand.getType());
            return new LogicalNotNode(op.getLine(), operand);
        }

        TypeInfo resultType = promotedUnaryResult(op.getLine(), op.getText(), operand.getType());
        if (op.getType() == CParser.PLUS) {
            return new UnaryPlusNode(op.getLine(), resultType, operand);
        }
        return new UnaryMinusNode(op.getLine(), resultType, operand);
    }

    // Processa cast_expression.
    @Override
    public ASTNode visitCast_expression(CParser.Cast_expressionContext ctx) {
        if (ctx.unary_expression() != null) {
            return visit(ctx.unary_expression());
        }

        TypeInfo targetType = typeFromSpecifier(ctx.type_specifier(), false);
        ExpressionNode source = asExpression(visit(ctx.cast_expression()));
        if (targetType.isVoid()) {
            return new CastNode(ctx.getStart().getLine(), TypeInfo.VOID, source);
        }
        if (!targetType.isArithmetic() || !source.getType().isArithmetic()) {
            typeError(ctx.getStart().getLine(), "cast", targetType, source.getType());
        }
        return new CastNode(ctx.getStart().getLine(), targetType, source);
    }

    // Processa multiplicative_expression quando a alternativa é * ou /.
    @Override
    public ASTNode visitMul_div(CParser.Mul_divContext ctx) {
        ExpressionNode result = asExpression(visit(ctx.cast_expression(0)));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.cast_expression().size(); i++) {
            Token op = ops.get(i - 1);
            ExpressionNode right = asExpression(visit(ctx.cast_expression(i)));
            TypeInfo resultType = arithmeticResult(op.getLine(), op.getText(), result.getType(), right.getType());
            ExpressionNode leftCast = implicitCastIfNeeded(resultType, result);
            ExpressionNode rightCast = implicitCastIfNeeded(resultType, right);
            result = binaryNode(op, resultType, leftCast, rightCast);
        }
        return result;
    }

    // Processa multiplicative_expression quando a alternativa é %.
    @Override
    public ASTNode visitMod(CParser.ModContext ctx) {
        ExpressionNode result = asExpression(visit(ctx.cast_expression(0)));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.cast_expression().size(); i++) {
            Token op = ops.get(i - 1);
            ExpressionNode right = asExpression(visit(ctx.cast_expression(i)));
            TypeInfo resultType = moduloResult(op.getLine(), result.getType(), right.getType());
            result = binaryNode(op, resultType, result, right);
        }
        return result;
    }

    // Processa additive_expression.
    @Override
    public ASTNode visitAdditive_expression(CParser.Additive_expressionContext ctx) {
        ExpressionNode result = asExpression(visit(ctx.multiplicative_expression(0)));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.multiplicative_expression().size(); i++) {
            Token op = ops.get(i - 1);
            ExpressionNode right = asExpression(visit(ctx.multiplicative_expression(i)));
            TypeInfo resultType = arithmeticResult(op.getLine(), op.getText(), result.getType(), right.getType());
            ExpressionNode leftCast = implicitCastIfNeeded(resultType, result);
            ExpressionNode rightCast = implicitCastIfNeeded(resultType, right);
            result = binaryNode(op, resultType, leftCast, rightCast);
        }
        return result;
    }

    // Processa relational_expression.
    @Override
    public ASTNode visitRelational_expression(CParser.Relational_expressionContext ctx) {
        ExpressionNode result = asExpression(visit(ctx.additive_expression(0)));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.additive_expression().size(); i++) {
            Token op = ops.get(i - 1);
            ExpressionNode right = asExpression(visit(ctx.additive_expression(i)));
            TypeInfo commonType = arithmeticResult(op.getLine(), op.getText(), result.getType(), right.getType());
            ExpressionNode leftCast = implicitCastIfNeeded(commonType, result);
            ExpressionNode rightCast = implicitCastIfNeeded(commonType, right);
            result = binaryNode(op, TypeInfo.INT, leftCast, rightCast);
        }
        return result;
    }

    // Processa equality_expression.
    @Override
    public ASTNode visitEquality_expression(CParser.Equality_expressionContext ctx) {
        ExpressionNode result = asExpression(visit(ctx.relational_expression(0)));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.relational_expression().size(); i++) {
            Token op = ops.get(i - 1);
            ExpressionNode right = asExpression(visit(ctx.relational_expression(i)));
            TypeInfo commonType = arithmeticResult(op.getLine(), op.getText(), result.getType(), right.getType());
            ExpressionNode leftCast = implicitCastIfNeeded(commonType, result);
            ExpressionNode rightCast = implicitCastIfNeeded(commonType, right);
            result = binaryNode(op, TypeInfo.INT, leftCast, rightCast);
        }
        return result;
    }

    // Processa logical_AND_expression.
    @Override
    public ASTNode visitLogical_AND_expression(CParser.Logical_AND_expressionContext ctx) {
        ExpressionNode result = asExpression(visit(ctx.equality_expression(0)));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.equality_expression().size(); i++) {
            Token op = ops.get(i - 1);
            ExpressionNode right = asExpression(visit(ctx.equality_expression(i)));
            if (!result.getType().isArithmetic() || !right.getType().isArithmetic()) {
                typeError(op.getLine(), op.getText(), result.getType(), right.getType());
            }
            result = binaryNode(op, TypeInfo.INT, result, right);
        }
        return result;
    }

    // Processa logical_OR_expression.
    @Override
    public ASTNode visitLogical_OR_expression(CParser.Logical_OR_expressionContext ctx) {
        ExpressionNode result = asExpression(visit(ctx.logical_AND_expression(0)));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.logical_AND_expression().size(); i++) {
            Token op = ops.get(i - 1);
            ExpressionNode right = asExpression(visit(ctx.logical_AND_expression(i)));
            if (!result.getType().isArithmetic() || !right.getType().isArithmetic()) {
                typeError(op.getLine(), op.getText(), result.getType(), right.getType());
            }
            result = binaryNode(op, TypeInfo.INT, result, right);
        }
        return result;
    }

    // Processa conditional_expression, incluindo operador ternário.
    @Override
    public ASTNode visitConditional_expression(CParser.Conditional_expressionContext ctx) {
        ExpressionNode condition = asExpression(visit(ctx.logical_OR_expression()));
        if (ctx.QUESTION() == null) {
            return condition;
        }

        checkScalarCondition(ctx.QUESTION().getSymbol().getLine(), "?:", condition.getType());
        ExpressionNode trueExpression = asExpression(visit(ctx.expression()));
        ExpressionNode falseExpression = asExpression(visit(ctx.conditional_expression()));

        TypeInfo resultType;
        if (trueExpression.getType().isArithmetic() && falseExpression.getType().isArithmetic()) {
            resultType = TypeInfo.of(trueExpression.getType().kind
                .usualArithmeticConversion(falseExpression.getType().kind));
            trueExpression = implicitCastIfNeeded(resultType, trueExpression);
            falseExpression = implicitCastIfNeeded(resultType, falseExpression);
        } else if (trueExpression.getType().sameStruct(falseExpression.getType())) {
            resultType = trueExpression.getType();
        } else {
            typeError(ctx.QUESTION().getSymbol().getLine(), "?:",
                trueExpression.getType(), falseExpression.getType());
            resultType = TypeInfo.UNKNOWN;
        }
        return new TernaryNode(ctx.QUESTION().getSymbol().getLine(),
            condition, trueExpression, falseExpression, resultType);
    }

    // Processa assignment_expression.
    @Override
    public ASTNode visitAssignment_expression(CParser.Assignment_expressionContext ctx) {
        if (ctx.conditional_expression() != null) {
            return visit(ctx.conditional_expression());
        }

        ExpressionNode left = asExpression(visit(ctx.unary_expression()));
        if (!isAssignableUnary(ctx.unary_expression())) {
            semanticError(ctx.assignment_operator().getStart().getLine(),
                "left side of assignment is not assignable.");
        }

        ExpressionNode right = asExpression(visit(ctx.assignment_expression()));
        Token op = operatorToken(ctx.assignment_operator());
        switch (op.getType()) {
            case CParser.ASSIGN:
                right = checkedImplicitCast(op.getLine(), op.getText(), left.getType(), right);
                break;
            case CParser.ADD_ASSIGN:
                checkImplicitConversion(op.getLine(), op.getText(), left.getType(),
                    arithmeticResult(op.getLine(), "+", left.getType(), right.getType()));
                right = implicitCastIfNeeded(left.getType(), right);
                break;
            case CParser.SUB_ASSIGN:
                checkImplicitConversion(op.getLine(), op.getText(), left.getType(),
                    arithmeticResult(op.getLine(), "-", left.getType(), right.getType()));
                right = implicitCastIfNeeded(left.getType(), right);
                break;
            case CParser.MUL_ASSIGN:
                checkImplicitConversion(op.getLine(), op.getText(), left.getType(),
                    arithmeticResult(op.getLine(), "*", left.getType(), right.getType()));
                right = implicitCastIfNeeded(left.getType(), right);
                break;
            case CParser.DIV_ASSIGN:
                checkImplicitConversion(op.getLine(), op.getText(), left.getType(),
                    arithmeticResult(op.getLine(), "/", left.getType(), right.getType()));
                right = implicitCastIfNeeded(left.getType(), right);
                break;
            case CParser.MOD_ASSIGN:
                checkImplicitConversion(op.getLine(), op.getText(), left.getType(),
                    moduloResult(op.getLine(), left.getType(), right.getType()));
                right = implicitCastIfNeeded(left.getType(), right);
                break;
            default:
                semanticError(op.getLine(), "unsupported assignment operator '" + op.getText() + "'.");
        }
        return new AssignmentNode(op.getLine(), op.getText(), left, right, left.getType());
    }

    // Processa expression com operador vírgula.
    @Override
    public ASTNode visitExpression(CParser.ExpressionContext ctx) {
        List<ExpressionNode> expressions = new ArrayList<>();
        for (CParser.Assignment_expressionContext expr : ctx.assignment_expression()) {
            expressions.add(asExpression(visit(expr)));
        }
        if (expressions.isEmpty()) return null;
        if (expressions.size() == 1) return expressions.get(0);
        ExpressionNode last = expressions.get(expressions.size() - 1);
        return new CommaExpressionNode(ctx.getStart().getLine(), expressions, last.getType());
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
        return ctx.IDENTIFIER() != null && lookupVar(ctx.IDENTIFIER().getText()) != null;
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
