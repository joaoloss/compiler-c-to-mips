package checker;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Stack;

import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNode;

import parser.CParser;
import parser.CParserBaseVisitor;
import typing.CType;

// Visitor sobre a parse tree gerada pelo ANTLR que realiza análise semântica.
//
// O fluxo é bottom-up para expressões: cada visit de expressão visita primeiro
// seus filhos, recebe o TypeInfo de cada subexpressão e decide o tipo da
// expressão maior. Ex:
//
//   int + float
//
// visitAdditive_expression visita "int", visita "float" e só então aplica
// a regra de conversão aritmética usual para retornar "float".
//
// Para declarações e statements o fluxo é mais contextual: algumas funções
// atualizam estado global temporário, como currentDeclType, currentFuncReturnType
// e loopDepth, para que visitantes mais abaixo saibam em que contexto estão.
public class SemanticChecker extends CParserBaseVisitor<SemanticChecker.TypeInfo> {

    // Tipo semântico propagado pelos visitors de expressão.
    //
    // CType sozinho diz apenas a categoria geral:
    //   INT_TYPE, FLOAT_TYPE, STRUCT_TYPE, ...
    //
    // Isso não basta para structs, porque duas variáveis podem ter o mesmo
    // CType.STRUCT_TYPE mas structs diferentes:
    //
    //   struct Point p;
    //   struct Person q;
    //
    // Ambas são STRUCT_TYPE, mas p.x deve procurar o campo "x" em Point,
    // não em Person. Por isso TypeInfo guarda:
    //
    //   kind       -> categoria base do tipo
    //   structName -> tag da struct, quando kind == STRUCT_TYPE
    //
    // Para tipos primitivos, structName fica null.
    static class TypeInfo {
        static final TypeInfo INT = new TypeInfo(CType.INT_TYPE, null);
        static final TypeInfo FLOAT = new TypeInfo(CType.FLOAT_TYPE, null);
        static final TypeInfo DOUBLE = new TypeInfo(CType.DOUBLE_TYPE, null);
        static final TypeInfo CHAR = new TypeInfo(CType.CHAR_TYPE, null);
        static final TypeInfo VOID = new TypeInfo(CType.VOID_TYPE, null);
        static final TypeInfo STRING = new TypeInfo(CType.STRING_TYPE, null);
        static final TypeInfo UNKNOWN = new TypeInfo(null, null);

        final CType kind;
        final String structName;

        // Construtor privado para forçar criação por fábricas estáticas.
        //
        // Isso evita espalhar "new TypeInfo(...)" pelo checker e deixa claro
        // quando estamos criando um tipo primitivo (of) ou uma struct nomeada
        // (struct).
        private TypeInfo(CType kind, String structName) {
            this.kind = kind;
            this.structName = structName;
        }

        // Fábrica para tipos que não carregam metadado extra.
        //
        // Retorna instâncias compartilhadas para primitivos, porque "int" é
        // sempre o mesmo tipo. Para STRUCT_TYPE, retorna struct(null), pois o
        // CType não sabe o nome da struct; esse nome só aparece em
        // struct_specifier.
        static TypeInfo of(CType kind) {
            if (kind == null) return UNKNOWN;
            switch (kind) {
                case INT_TYPE: return INT;
                case FLOAT_TYPE: return FLOAT;
                case DOUBLE_TYPE: return DOUBLE;
                case CHAR_TYPE: return CHAR;
                case VOID_TYPE: return VOID;
                case STRING_TYPE: return STRING;
                case STRUCT_TYPE: return struct(null);
            }
            return UNKNOWN;
        }

        // Fábrica para structs.
        //
        // name é o tag declarado em "struct name". Guardar esse nome é o que
        // permite:
        //   1. procurar os campos corretos em lookupStruct(name);
        //   2. distinguir "struct Point" de "struct Person" em compatibilidade.
        static TypeInfo struct(String name) {
            return new TypeInfo(CType.STRUCT_TYPE, name);
        }

        // Tipo desconhecido não representa uma regra da linguagem; é fallback
        // defensivo para evitar NullPointerException caso algum ramo da árvore
        // não produza tipo. Em geral, erros semânticos reais são emitidos antes.
        boolean isUnknown() {
            return kind == null;
        }

        // Verifica se o tipo pode participar das regras aritméticas.
        // Ex: int, char, float e double retornam true; struct/string/void false.
        boolean isArithmetic() {
            return kind != null && kind.isArithmetic();
        }

        // Verifica se o tipo é inteiro para o operador %. Neste recorte:
        // char e int são inteiros; float e double não são.
        boolean isInteger() {
            return kind != null && kind.isInteger();
        }

        // Usado para bloquear variáveis void e para validar return em funções void.
        boolean isVoid() {
            return kind == CType.VOID_TYPE;
        }

        // Usado em dois pontos principais:
        //   - bloquear struct em operadores como +, %, &&;
        //   - permitir resolução de campos no operador ponto.
        boolean isStruct() {
            return kind == CType.STRUCT_TYPE;
        }

        // Compara compatibilidade nominal de structs.
        //
        // Em C, structs com tags diferentes são tipos diferentes, mesmo que os
        // campos sejam iguais. Portanto:
        //
        //   struct A { int x; };
        //   struct B { int x; };
        //
        // A e B não são o mesmo tipo.
        //
        // Se alguma struct estiver sem nome, tratamos como compatível para não
        // criar falso erro em casos incompletos ou anônimos do nosso recorte.
        boolean sameStruct(TypeInfo that) {
            if (!this.isStruct() || !that.isStruct()) return false;
            if (this.structName == null || that.structName == null) return true;
            return this.structName.equals(that.structName);
        }

        // Texto usado em mensagens e impressão da tabela.
        //
        // Para struct nomeada, imprimimos "struct Point" em vez de só "struct",
        // porque isso deixa erros como "struct Point + int" muito mais claros.
        @Override
        public String toString() {
            if (isUnknown()) return "unknown";
            if (isStruct() && structName != null) return "struct " + structName;
            return kind.toString();
        }
    }

    // Entrada de variável na tabela de símbolos.
    //
    // varId é o lexema do identificador. type é TypeInfo para preservar tanto
    // tipos primitivos quanto "struct Point". lineDeclared é usado para emitir
    // erro de redeclaração indicando onde o símbolo anterior apareceu.
    private static class VarEntry {
        String varId;
        TypeInfo type;
        int lineDeclared;
    }

    // Entrada de função na tabela de símbolos.
    //
    // returnType e paramTypes formam a assinatura usada em chamadas:
    //   f(arg1, arg2)
    //
    // Ao visitar a chamada, o checker compara quantidade de argumentos e cada
    // TypeInfo real contra o TypeInfo esperado pela assinatura.
    private static class FuncEntry {
        String funcId;
        TypeInfo returnType;
        List<TypeInfo> paramTypes = new ArrayList<>();
        int lineDeclared;
    }

    // Entrada de struct na tabela de símbolos.
    //
    // structId é o tag nominal da struct. fields mapeia nome de campo para tipo:
    //
    //   struct Point { int x; float z; }
    //   fields = { "x" -> int, "z" -> float }
    //
    // Esse mapa é consultado em visitPostfix_expression quando aparece p.x.
    private static class StructEntry {
        String structId;
        Map<String, TypeInfo> fields = new LinkedHashMap<>(); // preserva ordem de declaração
        int lineDeclared;
    }

    // Um escopo léxico completo.
    //
    // Mantemos três mapas separados porque variável, função e struct têm
    // comportamentos diferentes na checagem. Isso também evita confundir o tipo
    // de uma variável chamada "Point" com a struct tag "Point".
    private static class SymbolTable {
        Map<String, VarEntry> variables = new LinkedHashMap<>();
        Map<String, FuncEntry> functions = new LinkedHashMap<>();
        Map<String, StructEntry> structs = new LinkedHashMap<>();
    }

    // Pilha de escopos.
    //
    // Regras:
    //   - índice 0 é o escopo global;
    //   - topo da pilha é o escopo atual;
    //   - buscas percorrem do topo para baixo para permitir shadowing;
    //   - blocos/funções empilham escopos e desempilham ao sair.
    private final Stack<SymbolTable> symbolsTablesStack = new Stack<>();

    // Tabela global de literais de string encontrados.
    //
    // Mesmo que string literal não seja um tipo declaravel na linguagem, ainda
    // guardamos os lexemas para impressão/depuração e para manter comportamento
    // dos testes com printf.
    private final Set<String> stringsTable = new LinkedHashSet<>();

    // Tipo declarado pela declaration atual.
    //
    // Ex: em "int x, y = 1", visitDeclaration calcula int uma vez e os
    // declaradores filhos leem currentDeclType para registrar x e y.
    private TypeInfo currentDeclType;

    // Tipo de retorno da função atualmente visitada.
    //
    // visitJump_statement usa este valor para validar "return expr;".
    private TypeInfo currentFuncReturnType;

    // Profundidade de laços while aninhados.
    //
    // break/continue são válidos apenas quando loopDepth > 0.
    private int loopDepth = 0;

    // Profundidade de listas de argumentos de função.
    //
    // String literal só é permitida dentro de argumento. Este contador permite:
    //   printf("x");  // ok
    //   char c = "x"; // erro
    private int callArgumentDepth = 0;

    // Gera nomes internos para structs anônimas, evitando colisão entre duas
    // definições sem tag em pontos diferentes do programa.
    private int anonymousStructCounter = 0;

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    // Ponto único de emissão de erro semântico.
    //
    // Em vez de cada visitor montar e lançar exceções manualmente, todos passam
    // por esta função. Isso garante o mesmo prefixo:
    //
    //   SEMANTIC ERROR (linha): mensagem
    //
    // App.java captura RuntimeException e imprime a mensagem.
    private void semanticError(int line, String msg) {
        throw new RuntimeException("SEMANTIC ERROR (" + line + "): " + msg);
    }

    // Erro padrão para operador que combina dois operandos incompatíveis.
    //
    // LHS = left-hand side  = operando da esquerda.
    // RHS = right-hand side = operando da direita.
    //
    // Exemplo em "p + 1":
    //   LHS -> tipo de p
    //   RHS -> tipo de 1
    //
    // Usado por +, -, *, /, %, atribuição, return e ternário quando há dois
    // tipos envolvidos na incompatibilidade.
    private void typeError(int line, String op, TypeInfo left, TypeInfo right) {
        semanticError(line, "incompatible types for operator '" + op
            + "', LHS is '" + left + "' and RHS is '" + right + "'.");
    }

    // Decide se um valor de tipo "source" pode ser usado em um contexto que
    // espera "target".
    //
    // Esta função NÃO é usada para calcular o tipo de "a + b". Ela é usada em
    // contextos de conversão implícita:
    //
    //   int x = expr;          // inicialização
    //   x = expr;              // atribuição
    //   return expr;           // retorno
    //   f(expr);               // argumento de função declarada
    //
    // Decisão de projeto neste trabalho: conversões entre tipos aritméticos são
    // permissivas no estilo C, inclusive narrowing:
    //
    //   int x = 3.14;    // aceito
    //   char c = 97.8;   // aceito
    //
    // Struct só converte para a mesma struct nominal. String literal e void não
    // convertem para tipos aritméticos.
    private boolean canImplicitlyConvert(TypeInfo target, TypeInfo source) {
        if (target == null || source == null) return false;
        if (target.isUnknown() || source.isUnknown()) return true;
        if (target.isArithmetic() && source.isArithmetic()) return true;
        if (target.isVoid() && source.isVoid()) return true;
        return target.sameStruct(source);
    }

    // Wrapper de canImplicitlyConvert que já emite erro com linha e operador.
    //
    // O parâmetro "op" não precisa ser um operador real da gramática; usamos
    // também "return" para deixar claro que a incompatibilidade ocorreu em um
    // comando de retorno.
    private void checkImplicitConversion(int line, String op, TypeInfo target, TypeInfo source) {
        if (!canImplicitlyConvert(target, source)) {
            typeError(line, op, target, source);
        }
    }

    // Verifica se um tipo pode ser usado em contexto condicional.
    //
    // Em C, expressões escalares podem ser testadas em if/while/!/?:
    // zero é falso, não-zero é verdadeiro. Como não implementamos ponteiros,
    // o nosso conjunto de escalares fica restrito aos aritméticos.
    //
    // Aceita:
    //   if (x)         // x int/char/float/double
    //
    // Rejeita:
    //   if (p)         // p struct
    //   if ("x")       // string literal
    private void checkScalarCondition(int line, String command, TypeInfo type) {
        if (type == null || type.isUnknown()) return;
        if (!type.isArithmetic()) {
            semanticError(line, "conditional expression in '" + command
                + "' is '" + type + "' instead of 'scalar'.");
        }
    }

    // Calcula o tipo de uma operação que exige dois operandos aritméticos.
    //
    // A função primeiro valida a categoria dos operandos. Se ambos forem
    // aritméticos, delega para CType.usualArithmeticConversion:
    //
    //   char + int      -> int
    //   int + float     -> float
    //   float + double  -> double
    //
    // Para operadores relacionais/equality, o caller usa esta função só como
    // validação de compatibilidade e depois força o resultado para int.
    private TypeInfo arithmeticResult(int line, String op, TypeInfo left, TypeInfo right) {
        if (left == null || right == null || !left.isArithmetic() || !right.isArithmetic()) {
            typeError(line, op, left, right);
        }
        return TypeInfo.of(left.kind.usualArithmeticConversion(right.kind));
    }

    // Calcula o tipo de "%".
    //
    // A gramática separa "%" em visitModulo porque a regra de tipo é diferente
    // de "*" e "/": resto só é definido para inteiros. O resultado também é int
    // porque char sofre promoção inteira antes da operação.
    private TypeInfo moduloResult(int line, TypeInfo left, TypeInfo right) {
        if (left == null || right == null || !left.isInteger() || !right.isInteger()) {
            typeError(line, "%", left, right);
        }
        return TypeInfo.INT;
    }

    // Calcula o resultado de operadores unários + e -.
    //
    // Eles só aceitam tipos aritméticos e aplicam promoção inteira:
    //
    //   +'a' -> int
    //   -'a' -> int
    //
    // Float/double continuam float/double.
    private TypeInfo promotedUnaryResult(int line, String op, TypeInfo type) {
        if (type == null || !type.isArithmetic()) {
            semanticError(line, "incompatible type for operator '" + op
                + "', operand is '" + type + "'.");
        }
        return TypeInfo.of(type.kind.promoteInteger());
    }

    // Extrai o token de operador de uma regra pequena.
    //
    // Algumas regras do parser, como assignment_operator e unary_operator,
    // não possuem um campo "op" nomeado. Em vez de depender de getText(),
    // percorremos os filhos até achar o terminal real e obter:
    //   - texto do operador;
    //   - linha correta para mensagem de erro;
    //   - tipo do token para switch.
    private Token operatorToken(ParserRuleContext ctx) {
        for (int i = 0; i < ctx.getChildCount(); i++) {
            ParseTree child = ctx.getChild(i);
            if (child instanceof TerminalNode) {
                return ((TerminalNode) child).getSymbol();
            }
        }
        return ctx.getStart();
    }

    // Coleta todos os tokens de operadores diretamente filhos de uma expressão.
    //
    // Regras como additive_expression têm a forma:
    //
    //   multiplicative_expression ((PLUS | MINUS) multiplicative_expression)*
    //
    // O parser expõe a lista de operandos, mas não uma lista unificada de
    // operadores. Esta função coleta os terminais PLUS/MINUS/*/... na ordem em
    // que aparecem para casar:
    //
    //   operandos: [a, b, c]
    //   operadores: [+, -]
    //
    // Na iteração i, combinamos result com operandos[i] usando operadores[i-1].
    private List<Token> operatorTokens(ParserRuleContext ctx) {
        List<Token> tokens = new ArrayList<>();
        for (int i = 0; i < ctx.getChildCount(); i++) {
            ParseTree child = ctx.getChild(i);
            if (child instanceof TerminalNode) {
                tokens.add(((TerminalNode) child).getSymbol());
            }
        }
        return tokens;
    }

    // Transforma um nó type_specifier da gramática em TypeInfo.
    //
    // Para tipos primitivos, basta converter o token inicial via CType.getType.
    //
    // Para struct, precisamos visitar struct_specifier porque há duas situações:
    //   struct Point;             // referência/declaração avançada simples
    //   struct Point { int x; };  // definição com campos
    //
    // Só visitStruct_specifier tem informação suficiente para registrar campos
    // e preservar o nome da struct.
    private TypeInfo typeFromSpecifier(CParser.Type_specifierContext ctx) {
        if (ctx.struct_specifier() != null) {
            return visit(ctx.struct_specifier());
        }
        return TypeInfo.of(CType.getType(ctx.getStart().getType()));
    }

    // Verifica se um identificador existe em algum namespace que aceitamos.
    //
    // Este checker mantém variáveis, funções e structs em mapas separados.
    // Um uso de IDENTIFIER em primary_expression precisa existir em pelo menos
    // um desses mapas; caso contrário, é identificador não declarado.
    //
    // A busca respeita shadowing porque lookupVar/lookupFunc/lookupStruct
    // percorrem a pilha do escopo atual para o global.
    private void checkEntry(Token t) {
        String id = t.getText();
        if (lookupVar(id) != null || lookupFunc(id) != null || lookupStruct(id) != null) {
            return;
        }
        semanticError(t.getLine(), "identifier '" + id + "' was not declared.");
    }

    // Procura uma variável respeitando escopo léxico.
    //
    // A pilha é organizada assim:
    //   índice 0            -> escopo global
    //   topo da pilha       -> escopo atual
    //
    // Procurar do topo para baixo permite shadowing:
    //   int x;
    //   { float x; }  // o x interno esconde o global dentro do bloco
    private VarEntry lookupVar(String id) {
        int currentScope = symbolsTablesStack.size() - 1;
        for (int i = currentScope; i >= 0; i--) {
            SymbolTable st = symbolsTablesStack.get(i);
            if (st.variables.containsKey(id)) return st.variables.get(id);
        }
        return null;
    }

    // Resolve o tipo de um IDENTIFIER usado como expressão primária.
    //
    // Ordem:
    //   1. variável -> seu tipo declarado;
    //   2. função   -> tipo de retorno;
    //   3. struct   -> TypeInfo.struct(tag).
    //
    // Na prática, expressões normais deveriam usar variáveis ou chamadas de
    // função. A terceira opção mantém compatibilidade com a checagem anterior,
    // que aceitava structs como entradas declaradas.
    private TypeInfo lookupType(Token t) {
        String id = t.getText();
        VarEntry var = lookupVar(id);
        if (var != null) return var.type;

        FuncEntry func = lookupFunc(id);
        if (func != null) return func.returnType;

        StructEntry struct = lookupStruct(id);
        if (struct != null) return TypeInfo.struct(struct.structId);

        return null;
    }

    // Procura função pelo nome.
    //
    // Funções são registradas principalmente no escopo global, mas a busca
    // ainda percorre a pilha toda para manter a mesma política geral dos outros
    // símbolos.
    private FuncEntry lookupFunc(String id) {
        int currentScope = symbolsTablesStack.size() - 1;
        for (int i = currentScope; i >= 0; i--) {
            SymbolTable st = symbolsTablesStack.get(i);
            if (st.functions.containsKey(id))
                return st.functions.get(id);
        }
        return null;
    }

    // Procura uma struct pelo tag.
    //
    // Exemplo:
    //   struct Point { int x; };
    //
    // lookupStruct("Point") retorna a entrada com o mapa:
    //   x -> int
    //
    // Esse mapa é necessário em p.x para descobrir o tipo final da expressão.
    private StructEntry lookupStruct(String id) {
        if (id == null) return null;
        int currentScope = symbolsTablesStack.size() - 1;
        for (int i = currentScope; i >= 0; i--) {
            SymbolTable st = symbolsTablesStack.get(i);
            if (st.structs.containsKey(id))
                return st.structs.get(id);
        }
        return null;
    }

    // Registra variável no escopo atual.
    //
    // Regras aplicadas:
    //   - redeclaração no mesmo escopo é erro;
    //   - shadowing de variável em escopo externo é permitido;
    //   - variável do tipo void é erro, pois void não representa objeto.
    //
    // A entrada guarda TypeInfo, não apenas CType, para preservar structName em
    // declarações como "struct Point p;".
    private void declareVar(String id, TypeInfo type, int line) {
        SymbolTable current = symbolsTablesStack.peek();
        if (current.variables.containsKey(id)) {
            semanticError(line, "variable '" + id + "' already declared at line "
                + current.variables.get(id).lineDeclared + ".");
        }
        if (type.isVoid()) {
            semanticError(line, "variable '" + id + "' declared with void type.");
        }
        VarEntry entry = new VarEntry();
        entry.varId = id;
        entry.type = type;
        entry.lineDeclared = line;
        current.variables.put(id, entry);
    }

    // -------------------------------------------------------------------------
    // Program entry
    // -------------------------------------------------------------------------

    // Raiz da análise semântica.
    //
    // O parser chama visitProgram no nó "program". Antes de visitar os filhos,
    // criamos a primeira tabela de símbolos da pilha: o escopo global.
    //
    // Tudo que for declarado fora de função fica nessa tabela. Escopos de função
    // e blocos serão empilhados temporariamente e removidos ao final de cada nó.
    @Override
    public TypeInfo visitProgram(CParser.ProgramContext ctx) {
        symbolsTablesStack.push(new SymbolTable()); // escopo global
        visitChildren(ctx);
        return TypeInfo.VOID;
    }

    // -------------------------------------------------------------------------
    // Declarations
    // -------------------------------------------------------------------------

    // Processa declaration:
    //
    //   type_specifier init_declarator_list? ';'
    //
    // Ex:
    //   int x, y = 1;
    //   struct Point p;
    //
    // currentDeclType funciona como contexto temporário para os filhos:
    // init_declarator não contém o type_specifier, então ele precisa ler o tipo
    // declarado a partir desta variável.
    @Override
    public TypeInfo visitDeclaration(CParser.DeclarationContext ctx) {
        currentDeclType = typeFromSpecifier(ctx.type_specifier());
        if (ctx.init_declarator_list() != null) {
            visit(ctx.init_declarator_list());
        }
        return TypeInfo.VOID;
    }

    // Processa declarador sem inicialização.
    //
    // Casos possíveis pela gramática:
    //   simple_declarator   -> variável comum: int x;
    //   function_declarator -> protótipo: int f(int a);
    //
    // Variável vai para o escopo atual. Protótipo vai para a tabela global de
    // funções, porque chamadas precisam consultar assinatura depois.
    @Override
    public TypeInfo visitNon_initialized_declarator(CParser.Non_initialized_declaratorContext ctx) {
        if (ctx.declarator() instanceof CParser.Simple_declaratorContext) {
            CParser.Simple_declaratorContext simple = (CParser.Simple_declaratorContext) ctx.declarator();
            declareVar(simple.IDENTIFIER().getText(), currentDeclType,
                simple.IDENTIFIER().getSymbol().getLine());
        } else if (ctx.declarator() instanceof CParser.Function_declaratorContext) {
            registerFunctionPrototype((CParser.Function_declaratorContext) ctx.declarator(), currentDeclType);
        }
        return TypeInfo.VOID;
    }

    // Processa declarador com inicialização.
    //
    // Fluxo:
    //   1. registra a variável com currentDeclType;
    //   2. visita a expressão da direita para inferir seu TypeInfo;
    //   3. valida se o tipo inferido pode converter para o tipo declarado.
    //
    // Ex:
    //   char c = 97.8;
    //
    // currentDeclType = char, initializerType = float. A conversão é aceita
    // por canImplicitlyConvert porque ambos são aritméticos.
    @Override
    public TypeInfo visitInitialized_declarator(CParser.Initialized_declaratorContext ctx) {
        if (ctx.declarator() instanceof CParser.Simple_declaratorContext) {
            CParser.Simple_declaratorContext simple = (CParser.Simple_declaratorContext) ctx.declarator();
            declareVar(simple.IDENTIFIER().getText(), currentDeclType,
                simple.IDENTIFIER().getSymbol().getLine());
            TypeInfo initializerType = visit(ctx.assignment_expression());
            checkImplicitConversion(ctx.getStart().getLine(), "=", currentDeclType, initializerType);
        } else {
            semanticError(ctx.getStart().getLine(), "function declarator cannot be initialized.");
        }
        return TypeInfo.VOID;
    }

    // Registra assinatura de protótipo de função.
    //
    // Ex:
    //   int soma(int, float);
    //
    // Guardamos:
    //   - nome da função;
    //   - tipo de retorno;
    //   - tipos dos parâmetros, mesmo quando os parâmetros não têm nome.
    //
    // Se a função já existe, mantemos a primeira entrada. A definição posterior
    // será tratada em visitFunction_definition.
    private void registerFunctionPrototype(CParser.Function_declaratorContext funcDecl, TypeInfo returnType) {
        String funcName = funcDecl.IDENTIFIER().getText();
        int line = funcDecl.IDENTIFIER().getSymbol().getLine();
        SymbolTable global = symbolsTablesStack.get(0);
        if (global.functions.containsKey(funcName)) return;
        FuncEntry entry = new FuncEntry();
        entry.funcId = funcName;
        entry.returnType = returnType;
        entry.lineDeclared = line;
        if (funcDecl.parameter_list() != null) {
            for (CParser.Parameter_declarationContext param : funcDecl.parameter_list().parameter_declaration()) {
                entry.paramTypes.add(typeFromSpecifier(param.type_specifier()));
            }
        }
        global.functions.put(funcName, entry);
    }

    // -------------------------------------------------------------------------
    // Functions
    // -------------------------------------------------------------------------

    // Processa function_definition:
    //
    //   type_specifier declarator compound_statement
    //
    // Fluxo semântico:
    //   1. infere o tipo de retorno;
    //   2. garante que o declarador é de função;
    //   3. registra/atualiza a função no escopo global;
    //   4. empilha um escopo para parâmetros e variáveis locais da função;
    //   5. registra parâmetros como variáveis locais;
    //   6. define currentFuncReturnType para validar "return";
    //   7. visita os itens do corpo;
    //   8. restaura contexto e desempilha o escopo.
    //
    // O corpo direto da função é visitado manualmente para que o escopo dos
    // parâmetros seja o mesmo escopo inicial do corpo.
    @Override
    public TypeInfo visitFunction_definition(CParser.Function_definitionContext ctx) {
        TypeInfo returnType = typeFromSpecifier(ctx.type_specifier());

        if (!(ctx.declarator() instanceof CParser.Function_declaratorContext)) {
            semanticError(ctx.getStart().getLine(), "expected function declarator.");
            return TypeInfo.VOID;
        }
        CParser.Function_declaratorContext funcDecl = (CParser.Function_declaratorContext) ctx.declarator();
        String funcName = funcDecl.IDENTIFIER().getText();
        int line = funcDecl.IDENTIFIER().getSymbol().getLine();

        SymbolTable global = symbolsTablesStack.get(0);
        FuncEntry entry;
        if (global.functions.containsKey(funcName)) {
            // Definição após protótipo: reutiliza a entrada já existente.
            entry = global.functions.get(funcName);
            entry.returnType = returnType;
        } else {
            entry = new FuncEntry();
            entry.funcId = funcName;
            entry.returnType = returnType;
            entry.lineDeclared = line;
            global.functions.put(funcName, entry);
        }

        symbolsTablesStack.push(new SymbolTable()); // escopo da função

        if (funcDecl.parameter_list() != null) {
            entry.paramTypes.clear(); // atualiza parâmetros com os da definição
            for (CParser.Parameter_declarationContext param : funcDecl.parameter_list().parameter_declaration()) {
                TypeInfo paramType = typeFromSpecifier(param.type_specifier());
                entry.paramTypes.add(paramType);
                if (param.IDENTIFIER() != null) {
                    declareVar(param.IDENTIFIER().getText(), paramType,
                        param.IDENTIFIER().getSymbol().getLine());
                }
            }
        }

        // Visita os block_items diretamente para evitar empilhar um segundo escopo
        // sobre o escopo de parâmetros da função.
        TypeInfo savedReturnType = currentFuncReturnType;
        currentFuncReturnType = returnType;
        for (CParser.Block_itemContext item : ctx.compound_statement().block_item()) {
            visit(item);
        }
        currentFuncReturnType = savedReturnType;

        symbolsTablesStack.pop();
        return TypeInfo.VOID;
    }

    // -------------------------------------------------------------------------
    // Scopes
    // -------------------------------------------------------------------------

    // Processa bloco "{ ... }" que não é o corpo direto de função.
    //
    // Cada bloco cria um novo escopo para permitir:
    //
    //   {
    //      int x;
    //   }
    //   // x não existe aqui fora
    //
    // O corpo direto de função é exceção: ele é visitado manualmente em
    // visitFunction_definition para compartilhar o escopo com os parâmetros.
    @Override
    public TypeInfo visitCompound_statement(CParser.Compound_statementContext ctx) {
        symbolsTablesStack.push(new SymbolTable());
        visitChildren(ctx);
        symbolsTablesStack.pop();
        return TypeInfo.VOID;
    }

    // -------------------------------------------------------------------------
    // Structs
    // -------------------------------------------------------------------------

    // Processa struct_specifier.
    //
    // Casos da gramática:
    //
    //   STRUCT IDENTIFIER
    //   STRUCT IDENTIFIER? '{' struct_declaration+ '}'
    //
    // Para "struct Point" sem corpo, retornamos TypeInfo.struct("Point").
    // Isso permite declarar variável de struct já conhecida ou forward-declared.
    //
    // Para "struct Point { int x; }", também montamos StructEntry.fields:
    //   x -> int
    //
    // Esse mapa é consultado depois pelo operador ponto.
    @Override
    public TypeInfo visitStruct_specifier(CParser.Struct_specifierContext ctx) {
        String structName = ctx.IDENTIFIER() != null ? ctx.IDENTIFIER().getText() : null;
        if (ctx.L_BRACE() == null) {
            // Referência a struct por nome. Não registramos aqui para preservar
            // declarações avançadas simples como "struct a;" sem campos.
            return TypeInfo.struct(structName);
        }

        if (structName == null) {
            structName = "<anonymous@" + ctx.getStart().getLine() + ":" + (++anonymousStructCounter) + ">";
        }

        int line = ctx.getStart().getLine();
        StructEntry structEntry = new StructEntry();
        structEntry.structId = structName;
        structEntry.lineDeclared = line;

        for (CParser.Struct_declarationContext fieldCtx : ctx.struct_declaration()) {
            TypeInfo fieldType = typeFromSpecifier(fieldCtx.type_specifier());
            // IDENTIFIER() retorna os nomes dos campos declarados nesta linha.
            for (TerminalNode idNode : fieldCtx.IDENTIFIER()) {
                structEntry.fields.put(idNode.getText(), fieldType);
            }
        }

        SymbolTable current = symbolsTablesStack.peek();
        if (!current.structs.containsKey(structName)) {
            current.structs.put(structName, structEntry);
        }

        return TypeInfo.struct(structName);
    }

    // -------------------------------------------------------------------------
    // Statements
    // -------------------------------------------------------------------------

    // Processa selection_statement:
    //
    //   if (expression) statement
    //   if (expression) statement else statement
    //
    // A condição é visitada primeiro para obter TypeInfo. Depois validamos se é
    // escalar aritmética. Só então visitamos os ramos, que podem criar novos
    // escopos se forem compound_statement.
    @Override
    public TypeInfo visitSelection_statement(CParser.Selection_statementContext ctx) {
        TypeInfo conditionType = visit(ctx.expression());
        checkScalarCondition(ctx.IF().getSymbol().getLine(), "if", conditionType);
        visit(ctx.statement(0));
        if (ctx.ELSE() != null) {
            visit(ctx.statement(1));
        }
        return TypeInfo.VOID;
    }

    // Processa iteration_statement:
    //
    //   while (expression) statement
    //
    // loopDepth é incrementado apenas enquanto visitamos o corpo. Assim,
    // visitJump_statement sabe se break/continue está dentro de algum laço.
    //
    // A condição é validada antes do corpo, do mesmo jeito que if.
    @Override
    public TypeInfo visitIteration_statement(CParser.Iteration_statementContext ctx) {
        TypeInfo conditionType = visit(ctx.expression());
        checkScalarCondition(ctx.WHILE().getSymbol().getLine(), "while", conditionType);
        loopDepth++;
        visit(ctx.statement());
        loopDepth--;
        return TypeInfo.VOID;
    }

    // Processa jump_statement:
    //
    //   break;
    //   continue;
    //   return;
    //   return expression;
    //
    // break/continue:
    //   válidos apenas quando loopDepth > 0.
    //
    // return:
    //   usa currentFuncReturnType, definido por visitFunction_definition.
    //   Se a função é void, "return expr;" é erro.
    //   Se a função não é void, "return;" é erro.
    //   Se há expressão, validamos conversão implícita para o tipo de retorno.
    @Override
    public TypeInfo visitJump_statement(CParser.Jump_statementContext ctx) {
        int line = ctx.getStart().getLine();
        boolean isOutsideLoop = loopDepth == 0;
        if ((ctx.BREAK() != null || ctx.CONTINUE() != null) && isOutsideLoop) {
            semanticError(line, (ctx.BREAK() != null ? "break" : "continue") + " outside loop.");
        }

        if (ctx.RETURN() != null) {
            boolean hasExpression = ctx.expression() != null;
            if (currentFuncReturnType != null && currentFuncReturnType.isVoid()) {
                if (hasExpression) {
                    semanticError(line, "return with a value in void function.");
                }
                return TypeInfo.VOID;
            }
            if (!hasExpression) {
                semanticError(line, "return without a value in non-void function.");
            }
            TypeInfo expressionType = visit(ctx.expression());
            checkImplicitConversion(line, "return", currentFuncReturnType, expressionType);
        }
        return TypeInfo.VOID;
    }

    // -------------------------------------------------------------------------
    // Expressions
    // -------------------------------------------------------------------------

    // Processa primary_expression, a folha mais comum das expressões.
    //
    // Casos:
    //   IDENTIFIER        -> busca na tabela e retorna tipo declarado
    //   INTEGER_CONSTANT  -> int
    //   FLOAT_CONSTANT    -> float, seguindo o token atual da gramática
    //   CHAR_CONSTANT     -> char
    //   STRING_LITERAL    -> string interno, permitido só em argumento de chamada
    //   '(' expression ')'-> propaga o tipo da expressão interna
    //
    // Esta função é a base da inferência: operadores mais altos combinam os
    // TypeInfo retornados por folhas como esta.
    @Override
    public TypeInfo visitPrimary_expression(CParser.Primary_expressionContext ctx) {
        if (ctx.IDENTIFIER() != null) {
            checkEntry(ctx.IDENTIFIER().getSymbol());
            return lookupType(ctx.IDENTIFIER().getSymbol());
        }
        if (ctx.INTEGER_CONSTANT() != null) {
            return TypeInfo.INT;
        }
        if (ctx.FLOAT_CONSTANT() != null) {
            return TypeInfo.FLOAT;
        }
        if (ctx.CHAR_CONSTANT() != null) {
            return TypeInfo.CHAR;
        }
        if (ctx.STRING_LITERAL() != null) {
            stringsTable.add(ctx.STRING_LITERAL().getText());
            if (callArgumentDepth == 0) {
                semanticError(ctx.STRING_LITERAL().getSymbol().getLine(),
                    "string literal is only allowed as function argument.");
            }
            return TypeInfo.STRING;
        }
        if (ctx.expression() != null) {
            return visit(ctx.expression());
        }
        return TypeInfo.UNKNOWN;
    }

    // Processa postfix_expression.
    //
    // Casos:
    //   primary
    //   expr.IDENTIFIER
    //   expr(args)
    //   expr++
    //   expr--
    //
    // Chamadas:
    //   - se a função foi declarada, validamos quantidade e tipo dos argumentos;
    //   - se não foi declarada, permitimos como função externa (ex: printf);
    //   - callArgumentDepth permite string literal apenas dentro dos argumentos.
    //
    // Acesso a campo:
    //   - a base precisa ser struct;
    //   - buscamos a StructEntry pelo structName;
    //   - retornamos o TypeInfo do campo.
    //
    // ++/--:
    //   - exigem alvo atribuível;
    //   - exigem tipo aritmético;
    //   - retornam o tipo original do alvo.
    @Override
    public TypeInfo visitPostfix_expression(CParser.Postfix_expressionContext ctx) {
        if (ctx.L_PAREN() != null) {
            String funcName = getFuncNameFromPostfix(ctx.postfix_expression());
            FuncEntry func = funcName != null ? lookupFunc(funcName) : null;

            int argCount = ctx.argument_expression_list() != null
                ? ctx.argument_expression_list().assignment_expression().size() : 0;
            if (func != null && argCount != func.paramTypes.size()) {
                semanticError(ctx.getStart().getLine(),
                    "function '" + funcName + "' expects " + func.paramTypes.size()
                    + " argument(s) but got " + argCount + ".");
            }

            List<TypeInfo> argTypes = new ArrayList<>();
            if (ctx.argument_expression_list() != null) {
                callArgumentDepth++;
                try {
                    for (CParser.Assignment_expressionContext arg :
                            ctx.argument_expression_list().assignment_expression()) {
                        argTypes.add(visit(arg));
                    }
                } finally {
                    callArgumentDepth--;
                }
            }

            if (func != null) {
                for (int i = 0; i < argTypes.size(); i++) {
                    TypeInfo expected = func.paramTypes.get(i);
                    TypeInfo actual = argTypes.get(i);
                    if (!canImplicitlyConvert(expected, actual)) {
                        semanticError(ctx.getStart().getLine(),
                            "function '" + funcName + "' argument " + (i + 1)
                            + " expects '" + expected + "' but got '" + actual + "'.");
                    }
                }
                return func.returnType;
            }

            if (funcName == null) {
                visit(ctx.postfix_expression());
            }
            // Funções externas não declaradas, como printf, são aceitas sem assinatura.
            return TypeInfo.INT;
        }

        if (ctx.DOT() != null) {
            TypeInfo baseType = visit(ctx.postfix_expression());
            if (baseType == null || !baseType.isStruct()) {
                semanticError(ctx.DOT().getSymbol().getLine(),
                    "operator '.' requires struct operand, got '" + baseType + "'.");
            }

            StructEntry struct = lookupStruct(baseType.structName);
            if (struct == null) {
                semanticError(ctx.DOT().getSymbol().getLine(),
                    "struct '" + baseType + "' has no known fields.");
            }

            String fieldName = ctx.IDENTIFIER().getText();
            if (!struct.fields.containsKey(fieldName)) {
                semanticError(ctx.IDENTIFIER().getSymbol().getLine(),
                    "struct '" + baseType + "' has no field named '" + fieldName + "'.");
            }
            return struct.fields.get(fieldName);
        }

        if (ctx.INCREMENT() != null || ctx.DECREMENT() != null) {
            TypeInfo targetType = visit(ctx.postfix_expression());
            Token op = ctx.INCREMENT() != null ? ctx.INCREMENT().getSymbol() : ctx.DECREMENT().getSymbol();
            if (!isAssignablePostfix(ctx.postfix_expression())) {
                semanticError(op.getLine(), "operand of '" + op.getText() + "' is not assignable.");
            }
            if (targetType == null || !targetType.isArithmetic()) {
                semanticError(op.getLine(), "incompatible type for operator '" + op.getText()
                    + "', operand is '" + targetType + "'.");
            }
            return targetType;
        }

        if (ctx.primary_expression() != null) {
            return visit(ctx.primary_expression());
        }

        return visitChildren(ctx);
    }

    // Processa unary_expression.
    //
    // Casos da gramática:
    //   postfix_expression
    //   ++ unary_expression
    //   -- unary_expression
    //   unary_operator cast_expression
    //
    // Para ++/-- prefixado:
    //   - o operando precisa ser atribuível, porque o operador modifica o valor;
    //   - o tipo precisa ser aritmético.
    //
    // Para !:
    //   - aceitamos condição escalar aritmética;
    //   - retornamos int, como booleano em C.
    //
    // Para + e -:
    //   - aceitamos aritméticos;
    //   - aplicamos promoção inteira.
    @Override
    public TypeInfo visitUnary_expression(CParser.Unary_expressionContext ctx) {
        if (ctx.postfix_expression() != null) {
            return visit(ctx.postfix_expression());
        }

        if (ctx.INCREMENT() != null || ctx.DECREMENT() != null) {
            TypeInfo targetType = visit(ctx.unary_expression());
            Token op = ctx.INCREMENT() != null ? ctx.INCREMENT().getSymbol() : ctx.DECREMENT().getSymbol();
            if (!isAssignableUnary(ctx.unary_expression())) {
                semanticError(op.getLine(), "operand of '" + op.getText() + "' is not assignable.");
            }
            if (targetType == null || !targetType.isArithmetic()) {
                semanticError(op.getLine(), "incompatible type for operator '" + op.getText()
                    + "', operand is '" + targetType + "'.");
            }
            return targetType;
        }

        TypeInfo operandType = visit(ctx.cast_expression());
        Token op = operatorToken(ctx.unary_operator());
        if (op.getType() == CParser.EXCLAMATION) {
            checkScalarCondition(op.getLine(), "!", operandType);
            return TypeInfo.INT;
        }
        return promotedUnaryResult(op.getLine(), op.getText(), operandType);
    }

    // Processa cast_expression.
    //
    // Casos:
    //   unary_expression
    //   '(' type_specifier ')' cast_expression
    //
    // Se não houver cast explícito, apenas propagamos o tipo do filho.
    //
    // Se houver cast:
    //   - cast para void é aceito e retorna void;
    //   - cast entre tipos aritméticos é aceito;
    //   - cast envolvendo struct/string é rejeitado neste recorte.
    //
    // Ex:
    //   (int) 3.14      -> int
    //   (float) 'a'     -> float
    //   (int) p         -> erro se p é struct
    @Override
    public TypeInfo visitCast_expression(CParser.Cast_expressionContext ctx) {
        if (ctx.unary_expression() != null) {
            return visit(ctx.unary_expression());
        }

        TypeInfo targetType = typeFromSpecifier(ctx.type_specifier());
        TypeInfo sourceType = visit(ctx.cast_expression());
        if (targetType.isVoid()) {
            return TypeInfo.VOID;
        }
        if (!targetType.isArithmetic() || sourceType == null || !sourceType.isArithmetic()) {
            typeError(ctx.getStart().getLine(), "cast", targetType, sourceType);
        }
        return targetType;
    }

    // Processa multiplicative_expression quando a alternativa é * ou /.
    //
    // A gramática permite sequência:
    //   a * b / c
    //
    // O cálculo é associativo à esquerda:
    //   result = tipo(a)
    //   result = tipo(result * b)
    //   result = tipo(result / c)
    //
    // Cada passo usa arithmeticResult, que valida operandos aritméticos e
    // aplica usualArithmeticConversion.
    @Override
    public TypeInfo visitMultiplicacao_divisao(CParser.Multiplicacao_divisaoContext ctx) {
        TypeInfo result = visit(ctx.cast_expression(0));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.cast_expression().size(); i++) {
            Token op = ops.get(i - 1);
            TypeInfo right = visit(ctx.cast_expression(i));
            result = arithmeticResult(op.getLine(), op.getText(), result, right);
        }
        return result;
    }

    // Processa multiplicative_expression quando a alternativa é %.
    //
    // A regra é separada de * e / porque "%" não aceita float/double.
    //
    // Ex:
    //   int % char    -> int
    //   float % int   -> erro
    //
    // Assim como * e /, sequências são tratadas da esquerda para a direita.
    @Override
    public TypeInfo visitModulo(CParser.ModuloContext ctx) {
        TypeInfo result = visit(ctx.cast_expression(0));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.cast_expression().size(); i++) {
            Token op = ops.get(i - 1);
            TypeInfo right = visit(ctx.cast_expression(i));
            result = moduloResult(op.getLine(), result, right);
        }
        return result;
    }

    // Processa additive_expression:
    //
    //   multiplicative_expression ((PLUS | MINUS) multiplicative_expression)*
    //
    // Ex:
    //   a + b - c
    //
    // O resultado é acumulado da esquerda para a direita. Cada combinação usa
    // arithmeticResult. Não há concatenação de string nem operação com struct
    // neste recorte, então ambos são rejeitados.
    @Override
    public TypeInfo visitAdditive_expression(CParser.Additive_expressionContext ctx) {
        TypeInfo result = visit(ctx.multiplicative_expression(0));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.multiplicative_expression().size(); i++) {
            Token op = ops.get(i - 1);
            TypeInfo right = visit(ctx.multiplicative_expression(i));
            result = arithmeticResult(op.getLine(), op.getText(), result, right);
        }
        return result;
    }

    // Processa relational_expression:
    //
    //   a < b
    //   a >= b
    //
    // Primeiro validamos que os dois lados são aritméticos. O tipo aritmético
    // resultante não é usado como resultado final; comparações em C produzem
    // inteiro lógico, então retornamos int.
    //
    // Em cadeia como "a < b < c", o primeiro resultado vira int e é comparado
    // com c, seguindo a estrutura da gramática.
    @Override
    public TypeInfo visitRelational_expression(CParser.Relational_expressionContext ctx) {
        TypeInfo result = visit(ctx.additive_expression(0));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.additive_expression().size(); i++) {
            Token op = ops.get(i - 1);
            TypeInfo right = visit(ctx.additive_expression(i));
            arithmeticResult(op.getLine(), op.getText(), result, right);
            result = TypeInfo.INT;
        }
        return result;
    }

    // Processa equality_expression:
    //
    //   a == b
    //   a != b
    //
    // Neste recorte aceitamos comparação de tipos aritméticos. O resultado é
    // int, pois não há tipo bool separado na gramática.
    //
    // Struct/string são rejeitados aqui para evitar comparações sem semântica
    // definida no subconjunto implementado.
    @Override
    public TypeInfo visitEquality_expression(CParser.Equality_expressionContext ctx) {
        TypeInfo result = visit(ctx.relational_expression(0));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.relational_expression().size(); i++) {
            Token op = ops.get(i - 1);
            TypeInfo right = visit(ctx.relational_expression(i));
            arithmeticResult(op.getLine(), op.getText(), result, right);
            result = TypeInfo.INT;
        }
        return result;
    }

    // Processa logical_AND_expression.
    //
    // Em C, && testa se os operandos são zero/não-zero e retorna int.
    // Como o projeto não implementa ponteiros, aceitamos somente aritméticos.
    //
    // O resultado parcial vira int para permitir cadeias:
    //   a && b && c
    @Override
    public TypeInfo visitLogical_AND_expression(CParser.Logical_AND_expressionContext ctx) {
        TypeInfo result = visit(ctx.equality_expression(0));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.equality_expression().size(); i++) {
            Token op = ops.get(i - 1);
            TypeInfo right = visit(ctx.equality_expression(i));
            if (!result.isArithmetic() || !right.isArithmetic()) {
                typeError(op.getLine(), op.getText(), result, right);
            }
            result = TypeInfo.INT;
        }
        return result;
    }

    // Processa logical_OR_expression.
    //
    // Mesma ideia de &&:
    //   operandos precisam ser aritméticos;
    //   resultado final é int.
    @Override
    public TypeInfo visitLogical_OR_expression(CParser.Logical_OR_expressionContext ctx) {
        TypeInfo result = visit(ctx.logical_AND_expression(0));
        List<Token> ops = operatorTokens(ctx);
        for (int i = 1; i < ctx.logical_AND_expression().size(); i++) {
            Token op = ops.get(i - 1);
            TypeInfo right = visit(ctx.logical_AND_expression(i));
            if (!result.isArithmetic() || !right.isArithmetic()) {
                typeError(op.getLine(), op.getText(), result, right);
            }
            result = TypeInfo.INT;
        }
        return result;
    }

    // Processa conditional_expression, incluindo operador ternário.
    //
    // Casos:
    //   logical_OR_expression
    //   cond ? expr_true : expr_false
    //
    // Sem "?": apenas propaga o tipo da expressão lógica.
    //
    // Com "?":
    //   1. condição precisa ser escalar aritmética;
    //   2. se os dois ramos são aritméticos, aplicamos usualArithmeticConversion;
    //   3. se os dois ramos são a mesma struct nominal, preservamos a struct;
    //   4. caso contrário, erro de tipo.
    @Override
    public TypeInfo visitConditional_expression(CParser.Conditional_expressionContext ctx) {
        TypeInfo conditionType = visit(ctx.logical_OR_expression());
        if (ctx.QUESTION() == null) {
            return conditionType;
        }

        checkScalarCondition(ctx.QUESTION().getSymbol().getLine(), "?:", conditionType);
        TypeInfo trueType = visit(ctx.expression());
        TypeInfo falseType = visit(ctx.conditional_expression());
        if (trueType.isArithmetic() && falseType.isArithmetic()) {
            return TypeInfo.of(trueType.kind.usualArithmeticConversion(falseType.kind));
        }
        if (trueType.sameStruct(falseType)) {
            return trueType;
        }
        typeError(ctx.QUESTION().getSymbol().getLine(), "?:", trueType, falseType);
        return TypeInfo.UNKNOWN;
    }

    // Processa assignment_expression.
    //
    // Casos:
    //   conditional_expression
    //   unary_expression assignment_operator assignment_expression
    //
    // Atribuição é recursiva à direita na gramática, então "a = b = 1" é
    // naturalmente analisado como:
    //   a = (b = 1)
    //
    // Fluxo para atribuição:
    //   1. infere tipo do lado esquerdo;
    //   2. verifica se o lado esquerdo é atribuível;
    //   3. infere tipo do lado direito;
    //   4. aplica regra do operador.
    //
    // Para "=" usamos conversão implícita direta.
    // Para "+=", por exemplo, simulamos:
    //   lhs = lhs + rhs
    // então primeiro calculamos arithmeticResult(lhs, rhs) e depois validamos
    // se esse resultado pode converter de volta para lhs.
    @Override
    public TypeInfo visitAssignment_expression(CParser.Assignment_expressionContext ctx) {
        if (ctx.conditional_expression() != null) {
            return visit(ctx.conditional_expression());
        }

        TypeInfo leftType = visit(ctx.unary_expression());
        if (!isAssignableUnary(ctx.unary_expression())) {
            semanticError(ctx.assignment_operator().getStart().getLine(),
                "left side of assignment is not assignable.");
        }

        TypeInfo rightType = visit(ctx.assignment_expression());
        Token op = operatorToken(ctx.assignment_operator());
        switch (op.getType()) {
            case CParser.ASSIGN:
                checkImplicitConversion(op.getLine(), op.getText(), leftType, rightType);
                break;
            case CParser.ADD_ASSIGN:
                checkImplicitConversion(op.getLine(), op.getText(), leftType,
                    arithmeticResult(op.getLine(), "+", leftType, rightType));
                break;
            case CParser.SUB_ASSIGN:
                checkImplicitConversion(op.getLine(), op.getText(), leftType,
                    arithmeticResult(op.getLine(), "-", leftType, rightType));
                break;
            case CParser.MUL_ASSIGN:
                checkImplicitConversion(op.getLine(), op.getText(), leftType,
                    arithmeticResult(op.getLine(), "*", leftType, rightType));
                break;
            case CParser.DIV_ASSIGN:
                checkImplicitConversion(op.getLine(), op.getText(), leftType,
                    arithmeticResult(op.getLine(), "/", leftType, rightType));
                break;
            case CParser.MOD_ASSIGN:
                checkImplicitConversion(op.getLine(), op.getText(), leftType,
                    moduloResult(op.getLine(), leftType, rightType));
                break;
            default:
                semanticError(op.getLine(), "unsupported assignment operator '" + op.getText() + "'.");
        }
        return leftType;
    }

    // Processa expression com operador vírgula.
    //
    // Gramática:
    //   assignment_expression (COMMA assignment_expression)*
    //
    // Todas as subexpressões são visitadas para detectar erros, mas o tipo final
    // da expressão completa é o tipo da última subexpressão.
    //
    // Ex:
    //   (x = 1, y = 2.0)
    // tem tipo float se "y = 2.0" tiver tipo float.
    @Override
    public TypeInfo visitExpression(CParser.ExpressionContext ctx) {
        TypeInfo result = TypeInfo.VOID;
        for (CParser.Assignment_expressionContext expr : ctx.assignment_expression()) {
            result = visit(expr);
        }
        return result;
    }

    // Verifica se uma unary_expression é lvalue simplificado.
    //
    // Nosso parser não tem ponteiros nem arrays, então os únicos alvos
    // atribuíveis aceitos são:
    //   identificador de variável
    //   campo de struct baseado em algo atribuível
    //
    // Como unary_expression pode ser "+x", "-x", "!x", cast etc., só aceitamos
    // quando ela reduz diretamente a uma postfix_expression atribuível.
    private boolean isAssignableUnary(CParser.Unary_expressionContext ctx) {
        return ctx != null && ctx.postfix_expression() != null && isAssignablePostfix(ctx.postfix_expression());
    }

    // Verifica se uma postfix_expression é atribuível.
    //
    // Aceitos:
    //   x
    //   p.x
    //
    // Rejeitados:
    //   1
    //   f()
    //   x++
    //
    // Para p.x, a atribuibilidade depende da base p ser atribuível. O tipo do
    // campo em si é validado separadamente em visitPostfix_expression.
    private boolean isAssignablePostfix(CParser.Postfix_expressionContext ctx) {
        if (ctx == null) return false;
        if (ctx.primary_expression() != null) {
            return isAssignablePrimary(ctx.primary_expression());
        }
        if (ctx.DOT() != null) {
            return isAssignablePostfix(ctx.postfix_expression());
        }
        return false;
    }

    // Caso base da análise de lvalue.
    //
    // Um IDENTIFIER só é atribuível se ele estiver na tabela de variáveis.
    // Se o mesmo texto for nome de função ou tag de struct, não pode aparecer
    // como destino de atribuição.
    private boolean isAssignablePrimary(CParser.Primary_expressionContext ctx) {
        if (ctx.IDENTIFIER() != null) {
            return lookupVar(ctx.IDENTIFIER().getText()) != null;
        }
        return false;
    }

    // Tenta extrair o nome de uma chamada direta.
    //
    // Para:
    //   f(a, b)
    // o callee é uma postfix_expression cuja base é primary_expression
    // IDENTIFIER("f"). Retornamos "f" para consultar a tabela de funções.
    //
    // Para casos mais complexos, retornamos null:
    //   obj.f()
    //   f()()
    //   (expr)()
    //
    // O subconjunto não implementa ponteiros de função, então só chamada direta
    // por identificador é tipada contra assinatura declarada.
    private String getFuncNameFromPostfix(CParser.Postfix_expressionContext ctx) {
        if (ctx == null) return null;
        if (ctx.primary_expression() != null && ctx.primary_expression().IDENTIFIER() != null) {
            return ctx.primary_expression().IDENTIFIER().getText();
        }
        if (ctx.DOT() != null || ctx.INCREMENT() != null || ctx.DECREMENT() != null || ctx.L_PAREN() != null) {
            return null;
        }
        return getFuncNameFromPostfix(ctx.postfix_expression());
    }

    // -------------------------------------------------------------------------
    // Printing
    // -------------------------------------------------------------------------

    // Imprime as tabelas que continuam na pilha ao fim da análise.
    //
    // Como escopos locais são desempilhados ao sair de funções/blocos, em uma
    // execução normal sobra apenas o escopo global. A impressão serve para
    // depuração e para comparar com as saídas esperadas dos testes.
    public void printTables() {
        int depth = 0;
        for (SymbolTable st : symbolsTablesStack) {
            System.out.println("=== Scope " + depth + (depth == 0 ? " (global)" : "") + " ===");
            printFunctions(st);
            printVariables(st);
            printStructs(st);
            depth++;
        }
        if (!stringsTable.isEmpty()) {
            System.out.println("Strings table:");
            int i = 0;
            for (String s : stringsTable) {
                System.out.println("  Entry " + i++ + " -- " + s);
            }
        }
    }

    // Imprime a tabela de funções de um escopo.
    //
    // Cada entrada mostra assinatura suficiente para verificar chamadas:
    //   nome, linha, tipo de retorno e lista de tipos dos parâmetros.
    private void printFunctions(SymbolTable st) {
        if (st.functions.isEmpty()) return;
        System.out.println("Functions:");
        int i = 0;
        for (FuncEntry fe : st.functions.values()) {
            System.out.println("  Entry " + i++ + " -- name: " + fe.funcId
                + ", line: " + fe.lineDeclared
                + ", return: " + fe.returnType
                + ", params: " + fe.paramTypes);
        }
    }

    // Imprime a tabela de variáveis de um escopo.
    //
    // O tipo impresso vem de TypeInfo. Por isso uma variável declarada como
    // "struct Point p" aparece como "struct Point", não apenas "struct".
    private void printVariables(SymbolTable st) {
        if (st.variables.isEmpty()) return;
        System.out.println("Variables:");
        int i = 0;
        for (VarEntry ve : st.variables.values()) {
            System.out.println("  Entry " + i++ + " -- name: " + ve.varId
                + ", line: " + ve.lineDeclared
                + ", type: " + ve.type);
        }
    }

    // Imprime a tabela de structs de um escopo.
    //
    // fields é o mapa usado pelo operador ponto:
    //   struct Point { int x; float z; }
    // imprime algo como:
    //   fields: {x=int, z=float}
    private void printStructs(SymbolTable st) {
        if (st.structs.isEmpty()) return;
        System.out.println("Structs:");
        int i = 0;
        for (StructEntry se : st.structs.values()) {
            System.out.println("  Entry " + i++ + " -- name: " + se.structId
                + ", line: " + se.lineDeclared
                + ", fields: " + se.fields);
        }
    }
}
