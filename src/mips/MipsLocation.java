package mips;

import typing.TypeInfo;

// Localizacao real de uma variavel no codigo MIPS.
class MipsLocation {
    enum Storage {
        GLOBAL,
        FRAME
    }

    final String name;
    final TypeInfo type;
    final Storage storage;
    final String label;
    final int offset;

    private MipsLocation(String name, TypeInfo type, Storage storage, String label, int offset) {
        this.name = name;
        this.type = type;
        this.storage = storage;
        this.label = label;
        this.offset = offset;
    }

    static MipsLocation global(String name, TypeInfo type, String label) {
        return new MipsLocation(name, type, Storage.GLOBAL, label, 0);
    }

    static MipsLocation frame(String name, TypeInfo type, int offset) {
        return new MipsLocation(name, type, Storage.FRAME, null, offset);
    }
}
