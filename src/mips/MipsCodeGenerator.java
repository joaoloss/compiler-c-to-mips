package mips;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ast.*;
import typing.CType;
import typing.TypeInfo;

// Gera assembly MIPS a partir da AST tipada.
public class MipsCodeGenerator {
    private MipsEmitter emitter;
    private MipsStringTable constants;
    private MipsLayout layout;

    private final Map<String, FunctionDefinitionNode> functions = new LinkedHashMap<>();
    private final Map<String, MipsLocation> globals = new LinkedHashMap<>();
    private final List<VariableDeclarationNode> globalDeclarations = new ArrayList<>();
    private final Map<String, MipsFrame> frames = new LinkedHashMap<>();
    private final Deque<Map<String, MipsLocation>> scopes = new ArrayDeque<>();
    private final Deque<MipsLoopContext> loops = new ArrayDeque<>();

    private MipsFrame currentFrame;

    public String generate(ProgramNode program) {
        emitter = new MipsEmitter();
        constants = new MipsStringTable(emitter);
        layout = new MipsLayout();
        functions.clear();
        globals.clear();
        globalDeclarations.clear();
        frames.clear();
        scopes.clear();
        loops.clear();
        currentFrame = null;

        collectDeclarations(program.getExternalDeclarations());
        emitGlobalData();
        buildFrames();
        emitText();
        return emitter.build();
    }

    private void collectDeclarations(List<ASTNode> nodes) {
        for (ASTNode node : nodes) {
            if (node instanceof DeclarationListNode) {
                collectDeclarations(new ArrayList<ASTNode>(((DeclarationListNode) node).getDeclarations()));
            } else if (node instanceof StructDeclarationNode) {
                layout.registerStruct((StructDeclarationNode) node);
            } else if (node instanceof FunctionDefinitionNode) {
                FunctionDefinitionNode function = (FunctionDefinitionNode) node;
                functions.put(function.getName(), function);
            } else if (node instanceof VariableDeclarationNode) {
                VariableDeclarationNode variable = (VariableDeclarationNode) node;
                globalDeclarations.add(variable);
                globals.put(variable.getName(), MipsLocation.global(
                    variable.getName(), variable.getType(), "g_" + variable.getName()));
            }
        }
    }

    private void emitGlobalData() {
        for (MipsLocation global : globals.values()) {
            if (global.type.isStruct()) {
                emitter.data(global.label + ": .space " + layout.sizeOf(global.type));
            } else if (global.type.kind == CType.DOUBLE_TYPE) {
                emitter.data(".align 3");
                emitter.data(global.label + ": .double 0.0");
            } else if (global.type.kind == CType.FLOAT_TYPE) {
                emitter.data(".align 2");
                emitter.data(global.label + ": .float 0.0");
            } else {
                emitter.data(global.label + ": .word 0");
            }
        }
    }

    private void buildFrames() {
        for (FunctionDefinitionNode function : functions.values()) {
            frames.put(function.getName(), MipsFrame.build(function, layout, emitter));
        }
    }

    private void emitText() {
        FunctionDefinitionNode main = functions.get("main");
        if (main == null) {
            throw new IllegalStateException("function 'main' was not defined.");
        }
        emitFunction(main);
        for (FunctionDefinitionNode function : functions.values()) {
            if (!"main".equals(function.getName())) {
                emitFunction(function);
            }
        }
    }

    private void emitFunction(FunctionDefinitionNode function) {
        currentFrame = frames.get(function.getName());
        scopes.clear();
        loops.clear();

        emitter.label(function.getName());
        emitPrologue();

        scopes.push(new LinkedHashMap<String, MipsLocation>());
        for (ParameterNode parameter : function.getParameters()) {
            if (parameter.getName() != null) {
                scopes.peek().put(parameter.getName(), currentFrame.params.get(parameter.getName()));
            }
        }

        if ("main".equals(function.getName())) {
            emitGlobalInitializers();
        }

        emitBlock(function.getBody());
        if (!function.getReturnType().isVoid()) {
            emitDefaultReturn(function.getReturnType());
        }
        emitter.text("j " + currentFrame.returnLabel);

        scopes.pop();
        emitter.label(currentFrame.returnLabel);
        emitEpilogue("main".equals(function.getName()));
        currentFrame = null;
    }

    private void emitPrologue() {
        emitter.text("addiu $sp, $sp, -" + currentFrame.frameSize);
        emitter.text("sw $fp, " + currentFrame.savedFpOffset() + "($sp)");
        emitter.text("sw $ra, " + currentFrame.savedRaOffset() + "($sp)");
        emitter.text("move $fp, $sp");
    }

    private void emitEpilogue(boolean isMain) {
        emitter.text("move $sp, $fp");
        emitter.text("lw $fp, " + currentFrame.savedFpOffset() + "($sp)");
        emitter.text("lw $ra, " + currentFrame.savedRaOffset() + "($sp)");
        emitter.text("addiu $sp, $sp, " + currentFrame.frameSize);
        if (isMain) {
            emitter.text("li $v0, 10");
            emitter.text("syscall");
        } else {
            emitter.text("jr $ra");
        }
    }

    private void emitDefaultReturn(TypeInfo type) {
        if (type.kind == CType.FLOAT_TYPE) {
            emitter.text("mtc1 $zero, $f0");
        } else if (type.kind == CType.DOUBLE_TYPE) {
            emitter.text("mtc1 $zero, $f0");
            emitter.text("mtc1 $zero, $f1");
        } else {
            emitter.text("li $v0, 0");
        }
    }

    private void emitGlobalInitializers() {
        for (VariableDeclarationNode global : globalDeclarations) {
            if (global.getInitializer() == null) {
                continue;
            }
            emitExpression(global.getInitializer());
            storeStackValueToLocation(globals.get(global.getName()), false);
        }
    }

    private void emitBlock(BlockNode block) {
        scopes.push(new LinkedHashMap<String, MipsLocation>());
        for (ASTNode item : block.getItems()) {
            if (item instanceof DeclarationNode) {
                emitDeclaration((DeclarationNode) item);
            } else if (item instanceof StatementNode) {
                emitStatement((StatementNode) item);
            }
        }
        scopes.pop();
    }

    private void emitDeclaration(DeclarationNode declaration) {
        if (declaration instanceof DeclarationListNode) {
            for (DeclarationNode child : ((DeclarationListNode) declaration).getDeclarations()) {
                emitDeclaration(child);
            }
        } else if (declaration instanceof VariableDeclarationNode) {
            VariableDeclarationNode variable = (VariableDeclarationNode) declaration;
            MipsLocation location = currentFrame.locals.get(variable);
            scopes.peek().put(variable.getName(), location);
            if (variable.getInitializer() != null) {
                emitExpression(variable.getInitializer());
                storeStackValueToLocation(location, false);
            }
        }
    }

    private void emitStatement(StatementNode statement) {
        if (statement instanceof BlockNode) {
            emitBlock((BlockNode) statement);
        } else if (statement instanceof ExpressionStatementNode) {
            ExpressionNode expression = ((ExpressionStatementNode) statement).getExpression();
            if (expression != null) {
                emitExpression(expression);
                discardStackValue(expression.getType());
            }
        } else if (statement instanceof IfNode) {
            emitIf((IfNode) statement);
        } else if (statement instanceof WhileNode) {
            emitWhile((WhileNode) statement);
        } else if (statement instanceof BreakNode) {
            emitter.text("j " + loops.peek().breakLabel);
        } else if (statement instanceof ContinueNode) {
            emitter.text("j " + loops.peek().continueLabel);
        } else if (statement instanceof ReturnNode) {
            emitReturn((ReturnNode) statement);
        }
    }

    private void emitIf(IfNode node) {
        String elseLabel = emitter.newLabel("else");
        String endLabel = emitter.newLabel("endif");
        emitExpression(node.getCondition());
        popAsBoolean(node.getCondition().getType(), "$t0");
        emitter.text("beq $t0, $zero, " + elseLabel);
        emitStatement(node.getThenBranch());
        emitter.text("j " + endLabel);
        emitter.label(elseLabel);
        if (node.getElseBranch() != null) {
            emitStatement(node.getElseBranch());
        }
        emitter.label(endLabel);
    }

    private void emitWhile(WhileNode node) {
        String startLabel = emitter.newLabel("while_start");
        String endLabel = emitter.newLabel("while_end");
        loops.push(new MipsLoopContext(startLabel, endLabel));
        emitter.label(startLabel);
        emitExpression(node.getCondition());
        popAsBoolean(node.getCondition().getType(), "$t0");
        emitter.text("beq $t0, $zero, " + endLabel);
        emitStatement(node.getBody());
        emitter.text("j " + startLabel);
        emitter.label(endLabel);
        loops.pop();
    }

    private void emitReturn(ReturnNode node) {
        if (node.getExpression() != null) {
            emitExpression(node.getExpression());
            popReturnValue(node.getExpression().getType());
        }
        emitter.text("j " + currentFrame.returnLabel);
    }

    private void emitExpression(ExpressionNode node) {
        if (node == null) {
            return;
        }
        if (node instanceof CastNode && node.getType().isVoid()) {
            emitExpression(((CastNode) node).getExpression());
            discardStackValue(((CastNode) node).getExpression().getType());
            return;
        }

        if (node instanceof IntegerLiteralNode) {
            emitter.text("li $t0, " + parseInteger(((IntegerLiteralNode) node).getValue()));
            pushInt("$t0");
        } else if (node instanceof CharLiteralNode) {
            emitter.text("li $t0, " + parseChar(((CharLiteralNode) node).getValue()));
            pushInt("$t0");
        } else if (node instanceof FloatLiteralNode) {
            String label = constants.floatLabel(((FloatLiteralNode) node).getValue());
            emitter.text("l.s $f0, " + label);
            pushFloat("$f0");
        } else if (node instanceof StringLiteralNode) {
            String label = constants.stringLabel(unescapeString(((StringLiteralNode) node).getValue()));
            emitter.text("la $t0, " + label);
            pushInt("$t0");
        } else if (node instanceof VariableExpressionNode) {
            emitLoadLocation(lookup(((VariableExpressionNode) node).getName()));
        } else if (node instanceof StructFieldAccessNode) {
            emitAddress(node);
            emitLoadFromAddress(node.getType());
        } else if (node instanceof AssignmentNode) {
            emitAssignment((AssignmentNode) node);
        } else if (node instanceof FunctionCallNode) {
            emitFunctionCall((FunctionCallNode) node);
        } else if (node instanceof CastNode) {
            emitCast(((CastNode) node).getExpression(), node.getType());
        } else if (node instanceof ImplicitCastNode) {
            emitCast(((ImplicitCastNode) node).getExpression(), node.getType());
        } else if (node instanceof TernaryNode) {
            emitTernary((TernaryNode) node);
        } else if (node instanceof CommaExpressionNode) {
            emitComma((CommaExpressionNode) node);
        } else if (node instanceof LogicalAndNode) {
            emitLogicalAnd((LogicalAndNode) node);
        } else if (node instanceof LogicalOrNode) {
            emitLogicalOr((LogicalOrNode) node);
        } else if (node instanceof PrefixIncrementNode || node instanceof PrefixDecrementNode
                || node instanceof PostfixIncrementNode || node instanceof PostfixDecrementNode) {
            emitIncrement((UnaryExpressionNode) node);
        } else if (node instanceof LogicalNotNode) {
            emitExpression(((LogicalNotNode) node).getExpression());
            popAsBoolean(((LogicalNotNode) node).getExpression().getType(), "$t0");
            emitter.text("seq $t0, $t0, $zero");
            pushInt("$t0");
        } else if (node instanceof UnaryPlusNode) {
            emitExpression(((UnaryPlusNode) node).getExpression());
        } else if (node instanceof UnaryMinusNode) {
            emitExpression(((UnaryMinusNode) node).getExpression());
            emitUnaryMinus(node.getType());
        } else if (node instanceof BinaryOpNode) {
            emitBinary((BinaryOpNode) node);
        } else {
            throw new IllegalStateException("unsupported expression node: " + node.getClass().getSimpleName());
        }
    }

    private void emitAssignment(AssignmentNode node) {
        if ("=".equals(node.getOperator())) {
            emitExpression(node.getRight());
        } else {
            emitExpression(node.getLeft());
            emitExpression(node.getRight());
            String op = node.getOperator().substring(0, 1);
            emitArithmetic(op, node.getType());
        }
        storeStackValueToLValue(node.getLeft(), true);
    }

    private void emitFunctionCall(FunctionCallNode node) {
        if ("printf".equals(node.getFunctionName())) {
            emitPrintf(node.getArguments());
            emitter.text("li $t0, 0");
            pushInt("$t0");
            return;
        }

        FunctionDefinitionNode function = functions.get(node.getFunctionName());
        if (function == null) {
            throw new IllegalStateException("function '" + node.getFunctionName() + "' is not defined.");
        }

        int argBytes = 0;
        for (ExpressionNode arg : node.getArguments()) {
            if (arg.getType().isStruct()) {
                throw new IllegalStateException("MIPS codegen does not pass structs by value.");
            }
            emitExpression(arg);
            argBytes += layout.sizeOf(arg.getType());
        }

        emitter.text("jal " + function.getName());
        if (argBytes > 0) {
            emitter.text("addiu $sp, $sp, " + argBytes);
        }
        pushReturnValue(node.getType());
    }

    private void emitPrintf(List<ExpressionNode> args) {
        if (args.isEmpty() || !(args.get(0) instanceof StringLiteralNode)) {
            return;
        }
        String format = unescapeString(((StringLiteralNode) args.get(0)).getValue());
        int argIndex = 1;
        StringBuilder literal = new StringBuilder();

        for (int i = 0; i < format.length(); i++) {
            char c = format.charAt(i);
            if (c != '%' || i + 1 >= format.length()) {
                literal.append(c);
                continue;
            }

            char spec = format.charAt(++i);
            if (spec == '%') {
                literal.append('%');
                continue;
            }

            emitLiteralPrint(literal);
            literal.setLength(0);
            if (argIndex < args.size()) {
                emitFormattedPrint(spec, args.get(argIndex++));
            }
        }
        emitLiteralPrint(literal);
    }

    private void emitLiteralPrint(StringBuilder literal) {
        if (literal.length() == 0) return;
        String label = constants.stringLabel(literal.toString());
        emitter.text("la $a0, " + label);
        emitter.text("li $v0, 4");
        emitter.text("syscall");
    }

    private void emitFormattedPrint(char spec, ExpressionNode arg) {
        emitExpression(arg);
        switch (spec) {
            case 'd':
            case 'i':
                popInt("$a0");
                emitter.text("li $v0, 1");
                emitter.text("syscall");
                break;
            case 'c':
                popInt("$a0");
                emitter.text("li $v0, 11");
                emitter.text("syscall");
                break;
            case 's':
                popInt("$a0");
                emitter.text("li $v0, 4");
                emitter.text("syscall");
                break;
            case 'f':
                if (arg.getType().kind == CType.DOUBLE_TYPE) {
                    popDouble("$f0");
                    emitter.text("mov.d $f12, $f0");
                    emitter.text("li $v0, 3");
                } else if (arg.getType().kind == CType.FLOAT_TYPE) {
                    popFloat("$f0");
                    emitter.text("mov.s $f12, $f0");
                    emitter.text("li $v0, 2");
                } else {
                    popInt("$t0");
                    emitter.text("mtc1 $t0, $f12");
                    emitter.text("cvt.s.w $f12, $f12");
                    emitter.text("li $v0, 2");
                }
                emitter.text("syscall");
                break;
            default:
                discardStackValue(arg.getType());
                break;
        }
    }

    private void emitCast(ExpressionNode source, TypeInfo target) {
        emitExpression(source);
        TypeInfo from = source.getType();
        if (target.sameType(from)) {
            return;
        }
        if (target.isVoid()) {
            discardStackValue(from);
            return;
        }
        if (target.kind == CType.INT_TYPE || target.kind == CType.CHAR_TYPE) {
            castToInt(from);
            pushInt("$t0");
        } else if (target.kind == CType.FLOAT_TYPE) {
            castToFloat(from);
            pushFloat("$f0");
        } else if (target.kind == CType.DOUBLE_TYPE) {
            castToDouble(from);
            pushDouble("$f0");
        } else {
            throw new IllegalStateException("unsupported cast to " + target);
        }
    }

    private void castToInt(TypeInfo from) {
        if (from.kind == CType.FLOAT_TYPE) {
            popFloat("$f0");
            emitter.text("cvt.w.s $f0, $f0");
            emitter.text("mfc1 $t0, $f0");
        } else if (from.kind == CType.DOUBLE_TYPE) {
            popDouble("$f0");
            emitter.text("cvt.w.d $f0, $f0");
            emitter.text("mfc1 $t0, $f0");
        } else {
            popInt("$t0");
        }
    }

    private void castToFloat(TypeInfo from) {
        if (from.kind == CType.DOUBLE_TYPE) {
            popDouble("$f0");
            emitter.text("cvt.s.d $f0, $f0");
        } else if (from.kind == CType.FLOAT_TYPE) {
            popFloat("$f0");
        } else {
            popInt("$t0");
            emitter.text("mtc1 $t0, $f0");
            emitter.text("cvt.s.w $f0, $f0");
        }
    }

    private void castToDouble(TypeInfo from) {
        if (from.kind == CType.FLOAT_TYPE) {
            popFloat("$f0");
            emitter.text("cvt.d.s $f0, $f0");
        } else if (from.kind == CType.DOUBLE_TYPE) {
            popDouble("$f0");
        } else {
            popInt("$t0");
            emitter.text("mtc1 $t0, $f0");
            emitter.text("cvt.d.w $f0, $f0");
        }
    }

    private void emitTernary(TernaryNode node) {
        String falseLabel = emitter.newLabel("ternary_false");
        String endLabel = emitter.newLabel("ternary_end");
        emitExpression(node.getCondition());
        popAsBoolean(node.getCondition().getType(), "$t0");
        emitter.text("beq $t0, $zero, " + falseLabel);
        emitExpression(node.getTrueExpression());
        emitter.text("j " + endLabel);
        emitter.label(falseLabel);
        emitExpression(node.getFalseExpression());
        emitter.label(endLabel);
    }

    private void emitComma(CommaExpressionNode node) {
        List<ExpressionNode> expressions = node.getExpressions();
        for (int i = 0; i < expressions.size(); i++) {
            ExpressionNode expression = expressions.get(i);
            emitExpression(expression);
            if (i + 1 < expressions.size()) {
                discardStackValue(expression.getType());
            }
        }
    }

    private void emitLogicalAnd(LogicalAndNode node) {
        String falseLabel = emitter.newLabel("and_false");
        String endLabel = emitter.newLabel("and_end");
        emitExpression(node.getLeft());
        popAsBoolean(node.getLeft().getType(), "$t0");
        emitter.text("beq $t0, $zero, " + falseLabel);
        emitExpression(node.getRight());
        popAsBoolean(node.getRight().getType(), "$t0");
        emitter.text("beq $t0, $zero, " + falseLabel);
        emitter.text("li $t0, 1");
        emitter.text("j " + endLabel);
        emitter.label(falseLabel);
        emitter.text("li $t0, 0");
        emitter.label(endLabel);
        pushInt("$t0");
    }

    private void emitLogicalOr(LogicalOrNode node) {
        String trueLabel = emitter.newLabel("or_true");
        String endLabel = emitter.newLabel("or_end");
        emitExpression(node.getLeft());
        popAsBoolean(node.getLeft().getType(), "$t0");
        emitter.text("bne $t0, $zero, " + trueLabel);
        emitExpression(node.getRight());
        popAsBoolean(node.getRight().getType(), "$t0");
        emitter.text("bne $t0, $zero, " + trueLabel);
        emitter.text("li $t0, 0");
        emitter.text("j " + endLabel);
        emitter.label(trueLabel);
        emitter.text("li $t0, 1");
        emitter.label(endLabel);
        pushInt("$t0");
    }

    private void emitIncrement(UnaryExpressionNode node) {
        ExpressionNode target = node.getExpression();
        boolean postfix = node instanceof PostfixIncrementNode || node instanceof PostfixDecrementNode;
        int delta = node instanceof PrefixDecrementNode || node instanceof PostfixDecrementNode ? -1 : 1;
        emitExpression(target);
        duplicateTopValue(target.getType());
        addImmediateToTop(target.getType(), delta);
        storeStackValueToLValue(target, false);
        if (!postfix) {
            discardStackValue(target.getType());
            emitExpression(target);
        }
    }

    private void emitUnaryMinus(TypeInfo type) {
        if (type.kind == CType.FLOAT_TYPE) {
            popFloat("$f0");
            emitter.text("neg.s $f0, $f0");
            pushFloat("$f0");
        } else if (type.kind == CType.DOUBLE_TYPE) {
            popDouble("$f0");
            emitter.text("neg.d $f0, $f0");
            pushDouble("$f0");
        } else {
            popInt("$t0");
            emitter.text("sub $t0, $zero, $t0");
            pushInt("$t0");
        }
    }

    private void emitBinary(BinaryOpNode node) {
        emitExpression(node.getLeft());
        emitExpression(node.getRight());

        if (node instanceof AddNode) emitArithmetic("+", node.getType());
        else if (node instanceof SubNode) emitArithmetic("-", node.getType());
        else if (node instanceof MulNode) emitArithmetic("*", node.getType());
        else if (node instanceof DivNode) emitArithmetic("/", node.getType());
        else if (node instanceof ModNode) emitArithmetic("%", TypeInfo.INT);
        else if (node instanceof LtNode) emitComparison("<", node.getLeft().getType());
        else if (node instanceof GtNode) emitComparison(">", node.getLeft().getType());
        else if (node instanceof LeNode) emitComparison("<=", node.getLeft().getType());
        else if (node instanceof GeNode) emitComparison(">=", node.getLeft().getType());
        else if (node instanceof EqNode) emitComparison("==", node.getLeft().getType());
        else if (node instanceof NeNode) emitComparison("!=", node.getLeft().getType());
        else throw new IllegalStateException("unsupported binary node: " + node.getClass().getSimpleName());
    }

    private void emitArithmetic(String op, TypeInfo type) {
        if (type.kind == CType.FLOAT_TYPE) {
            popFloat("$f2");
            popFloat("$f0");
            if ("+".equals(op)) emitter.text("add.s $f0, $f0, $f2");
            else if ("-".equals(op)) emitter.text("sub.s $f0, $f0, $f2");
            else if ("*".equals(op)) emitter.text("mul.s $f0, $f0, $f2");
            else if ("/".equals(op)) emitter.text("div.s $f0, $f0, $f2");
            else throw new IllegalStateException("unsupported float operator " + op);
            pushFloat("$f0");
        } else if (type.kind == CType.DOUBLE_TYPE) {
            popDouble("$f2");
            popDouble("$f0");
            if ("+".equals(op)) emitter.text("add.d $f0, $f0, $f2");
            else if ("-".equals(op)) emitter.text("sub.d $f0, $f0, $f2");
            else if ("*".equals(op)) emitter.text("mul.d $f0, $f0, $f2");
            else if ("/".equals(op)) emitter.text("div.d $f0, $f0, $f2");
            else throw new IllegalStateException("unsupported double operator " + op);
            pushDouble("$f0");
        } else {
            popInt("$t1");
            popInt("$t0");
            if ("+".equals(op)) emitter.text("add $t0, $t0, $t1");
            else if ("-".equals(op)) emitter.text("sub $t0, $t0, $t1");
            else if ("*".equals(op)) emitter.text("mul $t0, $t0, $t1");
            else if ("/".equals(op)) {
                emitter.text("div $t0, $t1");
                emitter.text("mflo $t0");
            } else if ("%".equals(op)) {
                emitter.text("div $t0, $t1");
                emitter.text("mfhi $t0");
            } else {
                throw new IllegalStateException("unsupported int operator " + op);
            }
            pushInt("$t0");
        }
    }

    private void emitComparison(String op, TypeInfo operandType) {
        if (operandType.kind == CType.FLOAT_TYPE || operandType.kind == CType.DOUBLE_TYPE) {
            emitFloatComparison(op, operandType.kind == CType.DOUBLE_TYPE);
            return;
        }

        popInt("$t1");
        popInt("$t0");
        if ("<".equals(op)) emitter.text("slt $t0, $t0, $t1");
        else if (">".equals(op)) emitter.text("sgt $t0, $t0, $t1");
        else if ("<=".equals(op)) emitter.text("sle $t0, $t0, $t1");
        else if (">=".equals(op)) emitter.text("sge $t0, $t0, $t1");
        else if ("==".equals(op)) emitter.text("seq $t0, $t0, $t1");
        else if ("!=".equals(op)) emitter.text("sne $t0, $t0, $t1");
        else throw new IllegalStateException("unsupported comparison " + op);
        pushInt("$t0");
    }

    private void emitFloatComparison(String op, boolean isDouble) {
        String trueLabel = emitter.newLabel("cmp_true");
        String endLabel = emitter.newLabel("cmp_end");
        String suffix = isDouble ? ".d" : ".s";
        if (isDouble) {
            popDouble("$f2");
            popDouble("$f0");
        } else {
            popFloat("$f2");
            popFloat("$f0");
        }

        if ("<".equals(op)) emitter.text("c.lt" + suffix + " $f0, $f2");
        else if ("<=".equals(op)) emitter.text("c.le" + suffix + " $f0, $f2");
        else if ("==".equals(op)) emitter.text("c.eq" + suffix + " $f0, $f2");
        else if (">".equals(op)) emitter.text("c.lt" + suffix + " $f2, $f0");
        else if (">=".equals(op)) emitter.text("c.le" + suffix + " $f2, $f0");
        else if ("!=".equals(op)) emitter.text("c.eq" + suffix + " $f0, $f2");
        else throw new IllegalStateException("unsupported float comparison " + op);

        if ("!=".equals(op)) {
            emitter.text("bc1f " + trueLabel);
        } else {
            emitter.text("bc1t " + trueLabel);
        }
        emitter.text("li $t0, 0");
        emitter.text("j " + endLabel);
        emitter.label(trueLabel);
        emitter.text("li $t0, 1");
        emitter.label(endLabel);
        pushInt("$t0");
    }

    private void emitAddress(ExpressionNode node) {
        if (node instanceof VariableExpressionNode) {
            MipsLocation location = lookup(((VariableExpressionNode) node).getName());
            emitLocationAddress(location);
            return;
        }
        if (node instanceof StructFieldAccessNode) {
            StructFieldAccessNode field = (StructFieldAccessNode) node;
            emitAddress(field.getBase());
            int offset = layout.fieldOffset(field.getBase().getType(), field.getFieldName());
            if (offset != 0) {
                emitter.text("addiu $t9, $t9, " + offset);
            }
            return;
        }
        throw new IllegalStateException("expression is not addressable: " + node.getClass().getSimpleName());
    }

    private void emitLocationAddress(MipsLocation location) {
        if (location.storage == MipsLocation.Storage.GLOBAL) {
            emitter.text("la $t9, " + location.label);
        } else {
            emitter.text("addiu $t9, $fp, " + location.offset);
        }
    }

    private void emitLoadLocation(MipsLocation location) {
        emitLocationAddress(location);
        emitLoadFromAddress(location.type);
    }

    private void emitLoadFromAddress(TypeInfo type) {
        if (type.isStruct()) {
            throw new IllegalStateException("MIPS codegen does not load whole structs as values.");
        }
        if (type.kind == CType.FLOAT_TYPE) {
            emitter.text("l.s $f0, 0($t9)");
            pushFloat("$f0");
        } else if (type.kind == CType.DOUBLE_TYPE) {
            emitter.text("lwc1 $f0, 0($t9)");
            emitter.text("lwc1 $f1, 4($t9)");
            pushDouble("$f0");
        } else {
            emitter.text("lw $t0, 0($t9)");
            pushInt("$t0");
        }
    }

    private void storeStackValueToLValue(ExpressionNode target, boolean pushStored) {
        if (target.getType().kind == CType.FLOAT_TYPE) {
            popFloat("$f0");
            emitAddress(target);
            emitter.text("s.s $f0, 0($t9)");
            if (pushStored) pushFloat("$f0");
        } else if (target.getType().kind == CType.DOUBLE_TYPE) {
            popDouble("$f0");
            emitAddress(target);
            emitter.text("swc1 $f0, 0($t9)");
            emitter.text("swc1 $f1, 4($t9)");
            if (pushStored) pushDouble("$f0");
        } else {
            popInt("$t0");
            emitAddress(target);
            emitter.text("sw $t0, 0($t9)");
            if (pushStored) pushInt("$t0");
        }
    }

    private void storeStackValueToLocation(MipsLocation location, boolean pushStored) {
        if (location.type.kind == CType.FLOAT_TYPE) {
            popFloat("$f0");
            emitLocationAddress(location);
            emitter.text("s.s $f0, 0($t9)");
            if (pushStored) pushFloat("$f0");
        } else if (location.type.kind == CType.DOUBLE_TYPE) {
            popDouble("$f0");
            emitLocationAddress(location);
            emitter.text("swc1 $f0, 0($t9)");
            emitter.text("swc1 $f1, 4($t9)");
            if (pushStored) pushDouble("$f0");
        } else {
            popInt("$t0");
            emitLocationAddress(location);
            emitter.text("sw $t0, 0($t9)");
            if (pushStored) pushInt("$t0");
        }
    }

    private void duplicateTopValue(TypeInfo type) {
        if (type.kind == CType.FLOAT_TYPE) {
            popFloat("$f0");
            pushFloat("$f0");
            pushFloat("$f0");
        } else if (type.kind == CType.DOUBLE_TYPE) {
            popDouble("$f0");
            pushDouble("$f0");
            pushDouble("$f0");
        } else {
            popInt("$t0");
            pushInt("$t0");
            pushInt("$t0");
        }
    }

    private void addImmediateToTop(TypeInfo type, int delta) {
        if (type.kind == CType.FLOAT_TYPE) {
            popFloat("$f0");
            emitter.text("li $t0, " + delta);
            emitter.text("mtc1 $t0, $f2");
            emitter.text("cvt.s.w $f2, $f2");
            emitter.text("add.s $f0, $f0, $f2");
            pushFloat("$f0");
        } else if (type.kind == CType.DOUBLE_TYPE) {
            popDouble("$f0");
            emitter.text("li $t0, " + delta);
            emitter.text("mtc1 $t0, $f2");
            emitter.text("cvt.d.w $f2, $f2");
            emitter.text("add.d $f0, $f0, $f2");
            pushDouble("$f0");
        } else {
            popInt("$t0");
            emitter.text("addiu $t0, $t0, " + delta);
            pushInt("$t0");
        }
    }

    private MipsLocation lookup(String name) {
        for (Map<String, MipsLocation> scope : scopes) {
            MipsLocation location = scope.get(name);
            if (location != null) {
                return location;
            }
        }
        MipsLocation global = globals.get(name);
        if (global != null) {
            return global;
        }
        throw new IllegalStateException("variable '" + name + "' was not allocated.");
    }

    private void pushInt(String reg) {
        emitter.text("addiu $sp, $sp, -4");
        emitter.text("sw " + reg + ", 0($sp)");
    }

    private void popInt(String reg) {
        emitter.text("lw " + reg + ", 0($sp)");
        emitter.text("addiu $sp, $sp, 4");
    }

    private void pushFloat(String reg) {
        emitter.text("addiu $sp, $sp, -4");
        emitter.text("s.s " + reg + ", 0($sp)");
    }

    private void popFloat(String reg) {
        emitter.text("l.s " + reg + ", 0($sp)");
        emitter.text("addiu $sp, $sp, 4");
    }

    private void pushDouble(String reg) {
        emitter.text("addiu $sp, $sp, -8");
        emitter.text("swc1 " + reg + ", 0($sp)");
        emitter.text("swc1 " + nextFpuReg(reg) + ", 4($sp)");
    }

    private void popDouble(String reg) {
        emitter.text("lwc1 " + reg + ", 0($sp)");
        emitter.text("lwc1 " + nextFpuReg(reg) + ", 4($sp)");
        emitter.text("addiu $sp, $sp, 8");
    }

    private String nextFpuReg(String reg) {
        int number = Integer.parseInt(reg.substring(2));
        return "$f" + (number + 1);
    }

    private void discardStackValue(TypeInfo type) {
        if (type == null || type.isVoid()) return;
        emitter.text("addiu $sp, $sp, " + layout.sizeOf(type));
    }

    private void popReturnValue(TypeInfo type) {
        if (type.kind == CType.FLOAT_TYPE) {
            popFloat("$f0");
        } else if (type.kind == CType.DOUBLE_TYPE) {
            popDouble("$f0");
        } else {
            popInt("$v0");
        }
    }

    private void pushReturnValue(TypeInfo type) {
        if (type == null || type.isVoid()) return;
        if (type.kind == CType.FLOAT_TYPE) {
            pushFloat("$f0");
        } else if (type.kind == CType.DOUBLE_TYPE) {
            pushDouble("$f0");
        } else {
            emitter.text("move $t0, $v0");
            pushInt("$t0");
        }
    }

    private void popAsBoolean(TypeInfo type, String targetReg) {
        if (type.kind == CType.FLOAT_TYPE) {
            String trueLabel = emitter.newLabel("bool_true");
            String endLabel = emitter.newLabel("bool_end");
            popFloat("$f0");
            emitter.text("mtc1 $zero, $f2");
            emitter.text("c.eq.s $f0, $f2");
            emitter.text("bc1f " + trueLabel);
            emitter.text("li " + targetReg + ", 0");
            emitter.text("j " + endLabel);
            emitter.label(trueLabel);
            emitter.text("li " + targetReg + ", 1");
            emitter.label(endLabel);
        } else if (type.kind == CType.DOUBLE_TYPE) {
            String trueLabel = emitter.newLabel("bool_true");
            String endLabel = emitter.newLabel("bool_end");
            popDouble("$f0");
            emitter.text("mtc1 $zero, $f2");
            emitter.text("mtc1 $zero, $f3");
            emitter.text("c.eq.d $f0, $f2");
            emitter.text("bc1f " + trueLabel);
            emitter.text("li " + targetReg + ", 0");
            emitter.text("j " + endLabel);
            emitter.label(trueLabel);
            emitter.text("li " + targetReg + ", 1");
            emitter.label(endLabel);
        } else {
            popInt(targetReg);
            emitter.text("sne " + targetReg + ", " + targetReg + ", $zero");
        }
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
}
