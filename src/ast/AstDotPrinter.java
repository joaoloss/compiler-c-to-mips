package ast;

import java.util.IdentityHashMap;
import java.util.Map;

// Emite a AST em DOT para visualização com GraphViz.
public class AstDotPrinter {
    private final StringBuilder out = new StringBuilder();
    private final Map<ASTNode, String> ids = new IdentityHashMap<>();
    private int nextId = 0;

    public String print(ASTNode root) {
        out.setLength(0);
        ids.clear();
        nextId = 0;
        out.append("digraph AST {\n");
        out.append("  graph [rankdir=TB, bgcolor=\"white\", pad=0.35, margin=0.15, nodesep=0.55, ranksep=0.75, splines=polyline, dpi=180];\n");
        out.append("  node [style=\"filled\", fillcolor=\"#f8fafc\", color=\"#334155\", penwidth=1.2, fontname=\"Menlo\", fontsize=12, margin=\"0.13,0.08\"];\n");
        out.append("  edge [color=\"#475569\", penwidth=1.1, arrowsize=0.7];\n");
        visit(root);
        out.append("}\n");
        return out.toString();
    }

    private void visit(ASTNode node) {
        if (node == null) return;
        String id = idOf(node);
        out.append("  ").append(id).append(" [label=\"")
            .append(escape(node.label())).append("\"];\n");
        for (ASTNode child : node.children()) {
            String childId = idOf(child);
            out.append("  ").append(id).append(" -> ").append(childId).append(";\n");
            visit(child);
        }
    }

    private String idOf(ASTNode node) {
        if (!ids.containsKey(node)) {
            ids.put(node, "n" + nextId++);
        }
        return ids.get(node);
    }

    private String escape(String text) {
        return text.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
