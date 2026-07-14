package mips;

// Acumula as secoes de dados e texto do programa MIPS.
class MipsEmitter {
    private final StringBuilder data = new StringBuilder();
    private final StringBuilder text = new StringBuilder();
    private int labelCounter = 0;

    void data(String line) {
        data.append(line).append('\n');
    }

    void text(String line) {
        text.append(line).append('\n');
    }

    void label(String label) {
        text.append(label).append(":\n");
    }

    String newLabel(String prefix) {
        return "L_" + prefix + "_" + (labelCounter++);
    }

    String build() {
        StringBuilder result = new StringBuilder();
        result.append(".data\n");
        result.append(data);
        result.append("\n.text\n");
        result.append(".globl main\n");
        result.append(text);
        return result.toString();
    }

    static String escapeString(String value) {
        StringBuilder escaped = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\n': escaped.append("\\n"); break;
                case '\t': escaped.append("\\t"); break;
                case '\r': escaped.append("\\r"); break;
                case '\b': escaped.append("\\b"); break;
                case '\f': escaped.append("\\f"); break;
                case '\\': escaped.append("\\\\"); break;
                case '"': escaped.append("\\\""); break;
                case 0: escaped.append("\\0"); break;
                default:
                    if (c < 32 || c > 126) {
                        escaped.append("\\").append((int) c);
                    } else {
                        escaped.append(c);
                    }
                    break;
            }
        }
        return escaped.toString();
    }
}
