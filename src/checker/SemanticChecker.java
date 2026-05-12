package checker;

import parser.CParserBaseVisitor;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.Stack;

import org.stringtemplate.v4.compiler.CodeGenerator.primary_return;

import parser.CParser;
import typing.CType;

public class SemanticChecker extends CParserBaseVisitor<Void> {
    // Implementação do visitante para realizar a checagem semântica
    
    private static class VarEntry {
        String varId;
        public CType type;
        public int lineDeclared;
    }

    private static class FuncEntry {
        String funcId;
        public CType returnType;
        public List<CType> paramTypes = new ArrayList<>();
        public int lineDeclared;
    }

    private static class StructEntry {
        String structId;
        public Map<String, CType> fields = new LinkedHashMap<>();
        public int lineDeclared;
    }

    private static class SymbolTable {
        Map<String, VarEntry> variables = new LinkedHashMap<>();
        Map<String, FuncEntry> functions = new LinkedHashMap<>();
        Map<String, StructEntry> structs = new LinkedHashMap<>();
    }

    private Stack<SymbolTable> symbolsTablesStack = new Stack<>();
    private Set<String> stringsTable = new LinkedHashSet<>();
}
