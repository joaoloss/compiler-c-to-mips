package code;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;

// Memoria simples: area global e pilha de frames com escopos locais.
// Ela substitui, de forma acadêmica, os activation records discutidos na Aula 06.
public class Memory {
    private final Map<String, Value> globals = new LinkedHashMap<>();
    private final Deque<Frame> frames = new ArrayDeque<>();

    public boolean hasFrame() {
        return !frames.isEmpty();
    }

    public void pushFrame() {
        // Cada chamada de função recebe um frame novo para parâmetros e locais.
        frames.push(new Frame());
    }

    public void popFrame() {
        frames.pop();
    }

    public void pushScope() {
        // Blocos internos criam escopos dentro do frame atual.
        currentFrame().pushScope();
    }

    public void popScope() {
        currentFrame().popScope();
    }

    public void declare(String name, Value value) {
        // Sem frame ativo estamos inicializando a área global.
        // Com frame ativo estamos declarando parâmetro ou variável local.
        if (hasFrame()) {
            currentFrame().declare(name, value.copy());
        } else {
            globals.put(name, value.copy());
        }
    }

    public Value load(String name) {
        return ref(name).copy();
    }

    public void store(String name, Value value) {
        Ref ref = find(name);
        ref.scope.put(name, value.copy());
    }

    Value ref(String name) {
        return find(name).scope.get(name);
    }

    private Ref find(String name) {
        // Busca lexical simplificada: escopos locais do frame atual antes da área global.
        if (hasFrame()) {
            Ref local = currentFrame().find(name);
            if (local != null) return local;
        }
        if (globals.containsKey(name)) {
            return new Ref(globals);
        }
        throw new IllegalStateException("variable '" + name + "' was not allocated.");
    }

    private Frame currentFrame() {
        if (!hasFrame()) {
            throw new IllegalStateException("there is no active frame.");
        }
        return frames.peek();
    }

    private static class Ref {
        final Map<String, Value> scope;

        Ref(Map<String, Value> scope) {
            this.scope = scope;
        }
    }

    private static class Frame {
        private final Deque<Map<String, Value>> scopes = new ArrayDeque<>();

        Frame() {
            pushScope();
        }

        void pushScope() {
            scopes.push(new LinkedHashMap<String, Value>());
        }

        void popScope() {
            scopes.pop();
        }

        void declare(String name, Value value) {
            scopes.peek().put(name, value);
        }

        Ref find(String name) {
            for (Map<String, Value> scope : scopes) {
                if (scope.containsKey(name)) {
                    return new Ref(scope);
                }
            }
            return null;
        }
    }
}
