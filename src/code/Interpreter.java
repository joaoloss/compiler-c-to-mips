package code;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ast.*;
import typing.CType;
import typing.TypeInfo;

// Interpretador da AST tipada, seguindo o modelo de pilha + memoria
public class Interpreter {
    private final DataStack stack = new DataStack();
    private final Memory memory = new Memory();
    private final Map<String, FunctionDefinitionNode> functions = new LinkedHashMap<>();
    private final Map<String, List<StructFieldNode>> structs = new LinkedHashMap<>();

    public int execute(ProgramNode program) {
        // Primeira passada runtime: separar definições que podem ser usadas depois.
        // Funções precisam ser conhecidas antes da chamada de main.
        collectDeclarations(program.getExternalDeclarations());
        // Segunda passada runtime: alocar globais e avaliar seus inicializadores.
        initializeGlobals(program.getExternalDeclarations());

        if (!functions.containsKey("main")) {
            runtimeError(program, "function 'main' was not defined.");
        }

        // O interpretador sempre começa em main, como um executável C tradicional.
        Value result = callFunction("main", Collections.<Value>emptyList(), program.getLine());
        return result.isVoid() ? 0 : result.asInt();
    }

    private void collectDeclarations(List<ASTNode> nodes) {
        for (ASTNode node : nodes) {
            if (node instanceof DeclarationListNode) {
                collectDeclarations(new ArrayList<ASTNode>(((DeclarationListNode) node).getDeclarations()));
            } else if (node instanceof StructDeclarationNode) {
                registerStruct((StructDeclarationNode) node);
            } else if (node instanceof FunctionDefinitionNode) {
                FunctionDefinitionNode function = (FunctionDefinitionNode) node;
                functions.put(function.getName(), function);
            }
        }
    }

    private void initializeGlobals(List<ASTNode> nodes) {
        for (ASTNode node : nodes) {
            if (node instanceof DeclarationListNode) {
                initializeGlobals(new ArrayList<ASTNode>(((DeclarationListNode) node).getDeclarations()));
            } else if (node instanceof VariableDeclarationNode) {
                declareVariable((VariableDeclarationNode) node);
            }
        }
    }

    private void registerStruct(StructDeclarationNode node) {
        structs.put(node.getName(), node.getFields());
    }

    private Value callFunction(String name, List<Value> args, int line) {
        // printf é o único símbolo externo com comportamento real nesta entrega.
        if ("printf".equals(name)) {
            return callPrintf(args);
        }

        FunctionDefinitionNode function = functions.get(name);
        if (function == null) {
            runtimeError(line, "function '" + name + "' is not defined.");
        }

        List<ParameterNode> params = function.getParameters();
        if (args.size() != params.size()) {
            runtimeError(line, "function '" + name + "' expects " + params.size()
                + " argument(s) but got " + args.size() + ".");
        }

        memory.pushFrame();
        try {
            // Parâmetros são declarados no frame novo. O Value é copiado em Memory,
            // mantendo passagem por valor, como definido para C no roteiro da aula.
            for (int i = 0; i < params.size(); i++) {
                ParameterNode param = params.get(i);
                if (param.getName() != null) {
                    memory.declare(param.getName(), args.get(i).convertTo(param.getType()));
                }
            }

            try {
                executeBlock(function.getBody());
            } catch (ReturnSignal signal) {
                // ReturnSignal interrompe a execução profunda do corpo e volta
                // diretamente para a chamada de função atual.
                if (function.getReturnType().isVoid()) {
                    return Value.ofVoid();
                }
                return signal.value.convertTo(function.getReturnType());
            }

            if (function.getReturnType().isVoid()) {
                return Value.ofVoid();
            }
            runtimeError(function, "function '" + name + "' ended without return.");
            return Value.ofVoid();
        } finally {
            memory.popFrame();
        }
    }

    private Value callPrintf(List<Value> args) {
        if (args.isEmpty()) {
            return Value.ofInt(0);
        }

        // Implementação mínima para os exemplos do projeto. Não é uma libc:
        // apenas percorre a string e consome argumentos para formatos básicos.
        String format = args.get(0).asString();
        StringBuilder output = new StringBuilder();
        int argIndex = 1;
        for (int i = 0; i < format.length(); i++) {
            char c = format.charAt(i);
            if (c != '%' || i + 1 >= format.length()) {
                output.append(c);
                continue;
            }

            char spec = format.charAt(++i);
            if (spec == '%') {
                output.append('%');
            } else if (argIndex < args.size()) {
                output.append(formatValue(spec, args.get(argIndex++)));
            } else {
                output.append('%').append(spec);
            }
        }
        System.out.print(output.toString());
        return Value.ofInt(output.length());
    }

    private String formatValue(char spec, Value value) {
        switch (spec) {
            case 'd':
            case 'i':
                return Integer.toString(value.asInt());
            case 'f':
                return Double.toString(value.asDouble());
            case 'c':
                return Character.toString((char) value.asInt());
            case 's':
                return value.asString();
            default:
                return "%" + spec;
        }
    }

    private void executeBlock(BlockNode block) {
        // Cada bloco cria um escopo. O frame continua sendo o da função atual.
        memory.pushScope();
        try {
            for (ASTNode item : block.getItems()) {
                executeItem(item);
            }
        } finally {
            memory.popScope();
        }
    }

    private void executeItem(ASTNode item) {
        if (item instanceof DeclarationNode) {
            executeDeclaration((DeclarationNode) item);
        } else if (item instanceof StatementNode) {
            executeStatement((StatementNode) item);
        }
    }

    private void executeDeclaration(DeclarationNode declaration) {
        if (declaration instanceof DeclarationListNode) {
            for (DeclarationNode child : ((DeclarationListNode) declaration).getDeclarations()) {
                executeDeclaration(child);
            }
        } else if (declaration instanceof StructDeclarationNode) {
            registerStruct((StructDeclarationNode) declaration);
        } else if (declaration instanceof VariableDeclarationNode) {
            declareVariable((VariableDeclarationNode) declaration);
        }
    }

    private void declareVariable(VariableDeclarationNode declaration) {
        Value value = declaration.getInitializer() == null
            ? defaultValue(declaration.getType())
            : evaluate(declaration.getInitializer()).convertTo(declaration.getType());
        memory.declare(declaration.getName(), value);
    }

    private void executeStatement(StatementNode statement) {
        // Statements não deixam valor na pilha. Quando possuem expressão,
        // o resultado é avaliado e descartado.
        if (statement instanceof BlockNode) {
            executeBlock((BlockNode) statement);
        } else if (statement instanceof ExpressionStatementNode) {
            ExpressionNode expression = ((ExpressionStatementNode) statement).getExpression();
            if (expression != null) evaluate(expression);
        } else if (statement instanceof IfNode) {
            executeIf((IfNode) statement);
        } else if (statement instanceof WhileNode) {
            executeWhile((WhileNode) statement);
        } else if (statement instanceof BreakNode) {
            // break/continue/return sobem pela pilha de chamadas Java como sinais
            // internos; isso evita propagar flags em todos os métodos de execução.
            throw new BreakSignal();
        } else if (statement instanceof ContinueNode) {
            throw new ContinueSignal();
        } else if (statement instanceof ReturnNode) {
            ReturnNode ret = (ReturnNode) statement;
            Value value = ret.getExpression() == null ? Value.ofVoid() : evaluate(ret.getExpression());
            throw new ReturnSignal(value);
        }
    }

    private void executeIf(IfNode node) {
        if (evaluate(node.getCondition()).isTrue()) {
            executeStatement(node.getThenBranch());
        } else if (node.getElseBranch() != null) {
            executeStatement(node.getElseBranch());
        }
    }

    private void executeWhile(WhileNode node) {
        while (evaluate(node.getCondition()).isTrue()) {
            try {
                executeStatement(node.getBody());
            } catch (ContinueSignal signal) {
                continue;
            } catch (BreakSignal signal) {
                break;
            }
        }
    }

    private Value evaluate(ExpressionNode node) {
        // Convenção central do interpretador: visitar expressão empilha o resultado;
        // evaluate remove esse resultado e o entrega ao chamador.
        visitExpression(node);
        return stack.popValue();
    }

    private void visitExpression(ExpressionNode node) {
        // Despacho simples por classe da AST. Não criamos outro visitor porque
        // a hierarquia de nós já é pequena e esta etapa deve seguir o laboratório.
        if (node instanceof IntegerLiteralNode) {
            stack.pushValue(Value.ofInt(parseInteger(((IntegerLiteralNode) node).getValue())));
        } else if (node instanceof FloatLiteralNode) {
            stack.pushValue(Value.ofFloat(Double.parseDouble(((FloatLiteralNode) node).getValue())));
        } else if (node instanceof CharLiteralNode) {
            stack.pushValue(Value.ofChar(parseChar(((CharLiteralNode) node).getValue())));
        } else if (node instanceof StringLiteralNode) {
            stack.pushValue(Value.ofString(unescapeString(((StringLiteralNode) node).getValue())));
        } else if (node instanceof VariableExpressionNode) {
            stack.pushValue(memory.load(((VariableExpressionNode) node).getName()));
        } else if (node instanceof StructFieldAccessNode) {
            stack.pushValue(lvalue(node).get().copy());
        } else if (node instanceof AssignmentNode) {
            visitAssignment((AssignmentNode) node);
        } else if (node instanceof FunctionCallNode) {
            visitFunctionCall((FunctionCallNode) node);
        } else if (node instanceof CastNode) {
            visitExpression(((CastNode) node).getExpression());
            stack.pushValue(stack.popValue().convertTo(node.getType()));
        } else if (node instanceof ImplicitCastNode) {
            visitExpression(((ImplicitCastNode) node).getExpression());
            stack.pushValue(stack.popValue().convertTo(node.getType()));
        } else if (node instanceof TernaryNode) {
            visitTernary((TernaryNode) node);
        } else if (node instanceof CommaExpressionNode) {
            visitComma((CommaExpressionNode) node);
        } else if (node instanceof LogicalAndNode) {
            visitLogicalAnd((LogicalAndNode) node);
        } else if (node instanceof LogicalOrNode) {
            visitLogicalOr((LogicalOrNode) node);
        } else if (node instanceof PrefixIncrementNode || node instanceof PrefixDecrementNode
                || node instanceof PostfixIncrementNode || node instanceof PostfixDecrementNode) {
            visitIncrement(node);
        } else if (node instanceof LogicalNotNode) {
            visitExpression(((LogicalNotNode) node).getExpression());
            stack.pushValue(Value.ofInt(stack.popValue().isTrue() ? 0 : 1));
        } else if (node instanceof UnaryPlusNode) {
            visitExpression(((UnaryPlusNode) node).getExpression());
            stack.pushValue(stack.popValue().convertTo(node.getType()));
        } else if (node instanceof UnaryMinusNode) {
            visitExpression(((UnaryMinusNode) node).getExpression());
            stack.pushValue(negate(stack.popValue(), node.getType()));
        } else if (node instanceof BinaryOpNode) {
            visitBinary((BinaryOpNode) node);
        } else {
            runtimeError(node, "unsupported expression node '" + node.getClass().getSimpleName() + "'.");
        }
    }

    private void visitAssignment(AssignmentNode node) {
        // O lado esquerdo precisa ser um lugar gravável, não apenas um valor.
        LValue target = lvalue(node.getLeft());
        Value right = evaluate(node.getRight());
        Value result;
        if ("=".equals(node.getOperator())) {
            result = right.convertTo(target.type());
        } else {
            result = applyCompoundAssignment(node, target.get(), right).convertTo(target.type());
        }
        target.set(result);
        stack.pushValue(result.copy());
    }

    private Value applyCompoundAssignment(AssignmentNode node, Value left, Value right) {
        String op = node.getOperator();
        if ("+=".equals(op)) return applyArithmetic("+", left, right, node.getType(), node);
        if ("-=".equals(op)) return applyArithmetic("-", left, right, node.getType(), node);
        if ("*=".equals(op)) return applyArithmetic("*", left, right, node.getType(), node);
        if ("/=".equals(op)) return applyArithmetic("/", left, right, node.getType(), node);
        if ("%=".equals(op)) return applyModulo(left, right, node);
        runtimeError(node, "unsupported assignment operator '" + op + "'.");
        return Value.ofVoid();
    }

    private void visitFunctionCall(FunctionCallNode node) {
        List<Value> args = new ArrayList<>();
        for (ExpressionNode arg : node.getArguments()) {
            args.add(evaluate(arg));
        }
        String name = node.getFunctionName();
        if (name == null) {
            runtimeError(node, "indirect function calls are not supported.");
        }
        stack.pushValue(callFunction(name, args, node.getLine()).convertTo(node.getType()));
    }

    private void visitTernary(TernaryNode node) {
        // Assim como em C, somente o ramo escolhido é avaliado.
        if (evaluate(node.getCondition()).isTrue()) {
            stack.pushValue(evaluate(node.getTrueExpression()).convertTo(node.getType()));
        } else {
            stack.pushValue(evaluate(node.getFalseExpression()).convertTo(node.getType()));
        }
    }

    private void visitComma(CommaExpressionNode node) {
        // O operador vírgula avalia tudo em ordem e produz o último valor.
        Value last = Value.ofVoid();
        for (ExpressionNode expression : node.getExpressions()) {
            last = evaluate(expression);
        }
        stack.pushValue(last.convertTo(node.getType()));
    }

    private void visitLogicalAnd(LogicalAndNode node) {
        // Curto-circuito: se a esquerda é falsa, a direita não é avaliada.
        visitExpression(node.getLeft());
        Value left = stack.popValue();
        if (!left.isTrue()) {
            stack.pushValue(Value.ofInt(0));
            return;
        }
        visitExpression(node.getRight());
        stack.pushValue(Value.ofInt(stack.popValue().isTrue() ? 1 : 0));
    }

    private void visitLogicalOr(LogicalOrNode node) {
        // Curto-circuito: se a esquerda é verdadeira, a direita não é avaliada.
        visitExpression(node.getLeft());
        Value left = stack.popValue();
        if (left.isTrue()) {
            stack.pushValue(Value.ofInt(1));
            return;
        }
        visitExpression(node.getRight());
        stack.pushValue(Value.ofInt(stack.popValue().isTrue() ? 1 : 0));
    }

    private void visitIncrement(ExpressionNode node) {
        UnaryExpressionNode unary = (UnaryExpressionNode) node;
        LValue target = lvalue(unary.getExpression());
        Value oldValue = target.get().copy();
        int delta = (node instanceof PrefixDecrementNode || node instanceof PostfixDecrementNode) ? -1 : 1;
        Value newValue = addDelta(oldValue, target.type(), delta);
        target.set(newValue);
        // Pós-fixado produz o valor antigo; pré-fixado produz o valor novo.
        if (node instanceof PostfixIncrementNode || node instanceof PostfixDecrementNode) {
            stack.pushValue(oldValue);
        } else {
            stack.pushValue(newValue.copy());
        }
    }

    private void visitBinary(BinaryOpNode node) {
        // A ordem dos pops é importante: a direita é empilhada por último.
        visitExpression(node.getLeft());
        visitExpression(node.getRight());
        Value right = stack.popValue();
        Value left = stack.popValue();

        if (node instanceof AddNode) stack.pushValue(applyArithmetic("+", left, right, node.getType(), node));
        else if (node instanceof SubNode) stack.pushValue(applyArithmetic("-", left, right, node.getType(), node));
        else if (node instanceof MulNode) stack.pushValue(applyArithmetic("*", left, right, node.getType(), node));
        else if (node instanceof DivNode) stack.pushValue(applyArithmetic("/", left, right, node.getType(), node));
        else if (node instanceof ModNode) stack.pushValue(applyModulo(left, right, node));
        else if (node instanceof LtNode) stack.pushValue(Value.ofInt(left.asDouble() < right.asDouble() ? 1 : 0));
        else if (node instanceof GtNode) stack.pushValue(Value.ofInt(left.asDouble() > right.asDouble() ? 1 : 0));
        else if (node instanceof LeNode) stack.pushValue(Value.ofInt(left.asDouble() <= right.asDouble() ? 1 : 0));
        else if (node instanceof GeNode) stack.pushValue(Value.ofInt(left.asDouble() >= right.asDouble() ? 1 : 0));
        else if (node instanceof EqNode) stack.pushValue(Value.ofInt(left.asDouble() == right.asDouble() ? 1 : 0));
        else if (node instanceof NeNode) stack.pushValue(Value.ofInt(left.asDouble() != right.asDouble() ? 1 : 0));
        else runtimeError(node, "unsupported binary operator.");
    }

    private Value applyArithmetic(String op, Value left, Value right, TypeInfo resultType, ASTNode node) {
        if (resultType.kind == CType.INT_TYPE || resultType.kind == CType.CHAR_TYPE) {
            int l = left.asInt();
            int r = right.asInt();
            if ("/".equals(op) && r == 0) runtimeError(node, "division by zero.");
            if ("+".equals(op)) return numericValue(resultType, l + r);
            if ("-".equals(op)) return numericValue(resultType, l - r);
            if ("*".equals(op)) return numericValue(resultType, l * r);
            if ("/".equals(op)) return numericValue(resultType, l / r);
        }

        double l = left.asDouble();
        double r = right.asDouble();
        if ("/".equals(op) && r == 0.0) runtimeError(node, "division by zero.");
        if ("+".equals(op)) return numericValue(resultType, l + r);
        if ("-".equals(op)) return numericValue(resultType, l - r);
        if ("*".equals(op)) return numericValue(resultType, l * r);
        if ("/".equals(op)) return numericValue(resultType, l / r);
        runtimeError(node, "unsupported arithmetic operator '" + op + "'.");
        return Value.ofVoid();
    }

    private Value applyModulo(Value left, Value right, ASTNode node) {
        int divisor = right.asInt();
        if (divisor == 0) runtimeError(node, "division by zero.");
        return Value.ofInt(left.asInt() % divisor);
    }

    private Value negate(Value value, TypeInfo type) {
        if (type.kind == CType.INT_TYPE || type.kind == CType.CHAR_TYPE) {
            return numericValue(type, -value.asInt());
        }
        return numericValue(type, -value.asDouble());
    }

    private Value addDelta(Value value, TypeInfo type, int delta) {
        if (type.kind == CType.FLOAT_TYPE || type.kind == CType.DOUBLE_TYPE) {
            return numericValue(type, value.asDouble() + delta);
        }
        return numericValue(type, value.asInt() + delta);
    }

    private Value numericValue(TypeInfo type, double value) {
        if (type.kind == CType.CHAR_TYPE) return Value.ofChar((int) value);
        if (type.kind == CType.INT_TYPE) return Value.ofInt((int) value);
        if (type.kind == CType.FLOAT_TYPE) return Value.ofFloat(value);
        if (type.kind == CType.DOUBLE_TYPE) return Value.ofDouble(value);
        runtimeError(0, "cannot create numeric value of type '" + type + "'.");
        return Value.ofVoid();
    }

    private Value defaultValue(TypeInfo type) {
        // Declarações sem inicializador recebem zero/default, suficiente para
        // o subconjunto usado nos testes da Entrega 06.
        if (type.kind == CType.CHAR_TYPE) return Value.ofChar(0);
        if (type.kind == CType.INT_TYPE) return Value.ofInt(0);
        if (type.kind == CType.FLOAT_TYPE) return Value.ofFloat(0.0);
        if (type.kind == CType.DOUBLE_TYPE) return Value.ofDouble(0.0);
        if (type.kind == CType.STRING_TYPE) return Value.ofString("");
        if (type.isStruct()) {
            Map<String, Value> fields = new LinkedHashMap<>();
            List<StructFieldNode> fieldNodes = structs.get(type.structName);
            if (fieldNodes != null) {
                for (StructFieldNode field : fieldNodes) {
                    fields.put(field.getName(), defaultValue(field.getType()));
                }
            }
            return Value.ofStruct(type, fields);
        }
        return Value.ofVoid();
    }

    private LValue lvalue(ExpressionNode node) {
        // LValue representa "onde escrever": variável simples ou campo de struct.
        if (node instanceof VariableExpressionNode) {
            VariableExpressionNode var = (VariableExpressionNode) node;
            return new VariableLocation(var.getName(), var.getType());
        }
        if (node instanceof StructFieldAccessNode) {
            StructFieldAccessNode field = (StructFieldAccessNode) node;
            LValue base = lvalue(field.getBase());
            return new FieldLocation(base, field.getFieldName(), field.getType());
        }
        runtimeError(node, "expression is not assignable.");
        return null;
    }

    private int parseInteger(String text) {
        return Integer.decode(text).intValue();
    }

    private int parseChar(String text) {
        String body = text.substring(1, text.length() - 1);
        if (!body.startsWith("\\")) {
            return body.charAt(0);
        }
        if (body.startsWith("\\x")) {
            return Integer.parseInt(body.substring(2), 16);
        }
        char escaped = body.charAt(1);
        switch (escaped) {
            case 'a': return 7;
            case 'b': return '\b';
            case 'f': return '\f';
            case 'n': return '\n';
            case 'r': return '\r';
            case 't': return '\t';
            case 'v': return 11;
            case '\\': return '\\';
            case '\'': return '\'';
            case '"': return '"';
            default: return escaped;
        }
    }

    private String unescapeString(String text) {
        String body = text.substring(1, text.length() - 1);
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (c != '\\' || i + 1 >= body.length()) {
                result.append(c);
                continue;
            }
            char escaped = body.charAt(++i);
            switch (escaped) {
                case 'a': result.append((char) 7); break;
                case 'b': result.append('\b'); break;
                case 'f': result.append('\f'); break;
                case 'n': result.append('\n'); break;
                case 'r': result.append('\r'); break;
                case 't': result.append('\t'); break;
                case 'v': result.append((char) 11); break;
                case '\\': result.append('\\'); break;
                case '\'': result.append('\''); break;
                case '"': result.append('"'); break;
                case '\n': break;
                default: result.append(escaped); break;
            }
        }
        return result.toString();
    }

    private void runtimeError(ASTNode node, String message) {
        runtimeError(node.getLine(), message);
    }

    private void runtimeError(int line, String message) {
        throw new RuntimeException("RUNTIME ERROR (" + line + "): " + message);
    }

    private interface LValue {
        // Abstrai variáveis e campos para que atribuição, += e ++ usem o mesmo código.
        Value get();
        void set(Value value);
        TypeInfo type();
    }

    private class VariableLocation implements LValue {
        private final String name;
        private final TypeInfo type;

        VariableLocation(String name, TypeInfo type) {
            this.name = name;
            this.type = type;
        }

        public Value get() {
            return memory.ref(name);
        }

        public void set(Value value) {
            memory.store(name, value.convertTo(type));
        }

        public TypeInfo type() {
            return type;
        }
    }

    private class FieldLocation implements LValue {
        private final LValue base;
        private final String fieldName;
        private final TypeInfo type;

        FieldLocation(LValue base, String fieldName, TypeInfo type) {
            this.base = base;
            this.fieldName = fieldName;
            this.type = type;
        }

        public Value get() {
            Value field = base.get().asStruct().get(fieldName);
            if (field == null) {
                runtimeError(0, "field '" + fieldName + "' was not allocated.");
            }
            return field;
        }

        public void set(Value value) {
            base.get().asStruct().put(fieldName, value.convertTo(type));
        }

        public TypeInfo type() {
            return type;
        }
    }

    private static class ReturnSignal extends RuntimeException {
        final Value value;

        ReturnSignal(Value value) {
            this.value = value;
        }
    }

    private static class BreakSignal extends RuntimeException {
    }

    private static class ContinueSignal extends RuntimeException {
    }
}
