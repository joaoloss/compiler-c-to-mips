package mips;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ast.*;
import typing.TypeInfo;

// Layout de um registro de ativacao MIPS para uma funcao.
class MipsFrame {
    private static final int SAVED_FP_OFFSET = 0;
    private static final int SAVED_RA_OFFSET = 4;
    private static final int FIRST_LOCAL_OFFSET = 8;

    final String returnLabel;
    final int frameSize;
    final Map<String, MipsLocation> params = new LinkedHashMap<>();
    final IdentityHashMap<VariableDeclarationNode, MipsLocation> locals = new IdentityHashMap<>();

    private MipsFrame(FunctionDefinitionNode function, String returnLabel, int frameSize) {
        this.returnLabel = returnLabel;
        this.frameSize = frameSize;
    }

    static MipsFrame build(FunctionDefinitionNode function, MipsLayout layout, MipsEmitter emitter) {
        LocalAllocator allocator = new LocalAllocator(layout);
        allocator.collect(function.getBody());
        int frameSize = MipsLayout.align(allocator.nextOffset, 8);

        MipsFrame frame = new MipsFrame(function, emitter.newLabel(function.getName() + "_return"), frameSize);
        frame.locals.putAll(allocator.locals);

        List<ParameterNode> parameters = function.getParameters();
        int bytesAfter = 0;
        for (int i = parameters.size() - 1; i >= 0; i--) {
            ParameterNode param = parameters.get(i);
            if (param.getName() == null) {
                continue;
            }
            ensurePassable(param.getType(), "parameter '" + param.getName() + "'");
            int offset = frameSize + bytesAfter;
            frame.params.put(param.getName(), MipsLocation.frame(param.getName(), param.getType(), offset));
            bytesAfter += layout.sizeOf(param.getType());
        }
        return frame;
    }

    int savedFpOffset() {
        return SAVED_FP_OFFSET;
    }

    int savedRaOffset() {
        return SAVED_RA_OFFSET;
    }

    private static void ensurePassable(TypeInfo type, String what) {
        if (type != null && type.isStruct()) {
            throw new IllegalStateException("MIPS codegen does not pass " + what + " by value.");
        }
    }

    private static class LocalAllocator {
        private final MipsLayout layout;
        private final IdentityHashMap<VariableDeclarationNode, MipsLocation> locals = new IdentityHashMap<>();
        private int nextOffset = FIRST_LOCAL_OFFSET;

        LocalAllocator(MipsLayout layout) {
            this.layout = layout;
        }

        void collect(ASTNode node) {
            if (node == null) return;
            if (node instanceof VariableDeclarationNode) {
                addLocal((VariableDeclarationNode) node);
                return;
            }
            if (node instanceof DeclarationListNode) {
                for (DeclarationNode child : ((DeclarationListNode) node).getDeclarations()) {
                    collect(child);
                }
                return;
            }
            if (node instanceof BlockNode) {
                for (ASTNode item : ((BlockNode) node).getItems()) {
                    collect(item);
                }
                return;
            }
            if (node instanceof IfNode) {
                collect(((IfNode) node).getThenBranch());
                collect(((IfNode) node).getElseBranch());
                return;
            }
            if (node instanceof WhileNode) {
                collect(((WhileNode) node).getBody());
            }
        }

        private void addLocal(VariableDeclarationNode declaration) {
            TypeInfo type = declaration.getType();
            nextOffset = MipsLayout.align(nextOffset, layout.alignmentOf(type));
            locals.put(declaration, MipsLocation.frame(declaration.getName(), type, nextOffset));
            nextOffset += layout.sizeOf(type);
        }
    }
}
