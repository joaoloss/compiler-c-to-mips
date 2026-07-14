package mips;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ast.StructDeclarationNode;
import ast.StructFieldNode;
import typing.CType;
import typing.TypeInfo;

// Calcula tamanhos e offsets usados pelo back-end MIPS.
class MipsLayout {
    private final Map<String, StructLayout> structs = new LinkedHashMap<>();

    void registerStruct(StructDeclarationNode node) {
        if (node.getName() == null || structs.containsKey(node.getName())) {
            return;
        }
        structs.put(node.getName(), new StructLayout(node.getFields()));
    }

    int sizeOf(TypeInfo type) {
        if (type == null || type.isVoid()) return 0;
        if (type.isStruct()) {
            StructLayout struct = structs.get(type.structName);
            if (struct == null) {
                throw new IllegalStateException("unknown struct layout: " + type);
            }
            return struct.size;
        }
        if (type.kind == CType.DOUBLE_TYPE) return 8;
        return 4;
    }

    int alignmentOf(TypeInfo type) {
        if (type != null && type.kind == CType.DOUBLE_TYPE) return 8;
        if (type != null && type.isStruct()) {
            StructLayout struct = structs.get(type.structName);
            return struct == null ? 4 : struct.alignment;
        }
        return 4;
    }

    int fieldOffset(TypeInfo structType, String fieldName) {
        StructLayout struct = structs.get(structType.structName);
        if (struct == null || !struct.fields.containsKey(fieldName)) {
            throw new IllegalStateException("unknown field '" + fieldName + "' in " + structType);
        }
        return struct.fields.get(fieldName).offset;
    }

    static int align(int value, int alignment) {
        if (alignment <= 1) return value;
        int remainder = value % alignment;
        return remainder == 0 ? value : value + alignment - remainder;
    }

    private class StructLayout {
        final Map<String, FieldLayout> fields = new LinkedHashMap<>();
        final int size;
        final int alignment;

        StructLayout(List<StructFieldNode> fieldNodes) {
            int offset = 0;
            int maxAlignment = 4;
            for (StructFieldNode field : fieldNodes) {
                int fieldAlignment = alignmentOf(field.getType());
                maxAlignment = Math.max(maxAlignment, fieldAlignment);
                offset = align(offset, fieldAlignment);
                fields.put(field.getName(), new FieldLayout(offset));
                offset += sizeOf(field.getType());
            }
            alignment = maxAlignment;
            size = align(offset, maxAlignment);
        }
    }

    private static class FieldLayout {
        final int offset;

        FieldLayout(int offset) {
            this.offset = offset;
        }
    }
}
