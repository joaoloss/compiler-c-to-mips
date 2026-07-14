package mips;

import java.util.LinkedHashMap;
import java.util.Map;

// Tabela de constantes emitidas em .data: strings e literais float/double.
class MipsStringTable {
    private final MipsEmitter emitter;
    private final Map<String, String> strings = new LinkedHashMap<>();
    private final Map<String, String> floats = new LinkedHashMap<>();

    MipsStringTable(MipsEmitter emitter) {
        this.emitter = emitter;
    }

    String stringLabel(String value) {
        String key = value;
        if (!strings.containsKey(key)) {
            String label = "str_" + strings.size();
            strings.put(key, label);
            emitter.data(label + ": .asciiz \"" + MipsEmitter.escapeString(value) + "\"");
        }
        return strings.get(key);
    }

    String floatLabel(String value) {
        String key = value;
        if (!floats.containsKey(key)) {
            String label = "flt_" + floats.size();
            floats.put(key, label);
            emitter.data(".align 2");
            emitter.data(label + ": .float " + value);
        }
        return floats.get(key);
    }

}
