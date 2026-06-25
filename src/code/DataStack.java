package code;

import java.util.Stack;

// Pilha de temporarios usada pela avaliacao das expressoes.
// Cada visita de expressão deixa exatamente um Value no topo da pilha.
@SuppressWarnings("serial")
public class DataStack extends Stack<Value> {
    public void pushValue(Value value) {
        push(value);
    }

    public Value popValue() {
        return pop();
    }
}
