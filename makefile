# Comando do compilador Java
JAVAC=javac
# Comando da JVM
JAVA=java
# Caminho para o arquivo JAR do ANTLR
ANTLR_PATH=/Users/Arthur/Documents/UFES/26-1/Compiladores/Trabalho-Compiladores/tools/antlr-4.13.2-complete.jar
# Opção de configuração do CLASSPATH para o ambiente Java
CLASS_PATH_OPTION=-cp bin:.:$(ANTLR_PATH)
# Configuração do comando de compilação do ANTLR
ANTLR4=$(JAVA) -jar $(ANTLR_PATH)
# Configuração do ambiente de teste do ANTLR
GRUN=$(JAVA) $(CLASS_PATH_OPTION) org.antlr.v4.gui.TestRig
# Nome da gramática
GRAMMAR_NAME=C
# Nome arquivo do lexer
LEXER_NAME=CLexer.g
# Nome do arquivo do parser
PARSER_NAME=CParser.g
# Regra inicial da gramática
INITIAL_RULE=program
# Diretório para aonde vão os arquivos gerados
GEN_PATH=src/parser
# Diretório de entrada contendo os arquivos de teste
IN_DIR=../../in
# Diretório de saída para os arquivos de teste processados contendo os tokens identificados para cada arquivo de teste
OUT_DIR=../../out
AST_OUT=ast.dot
DOT_OUT=$(or $(OUT),$(AST_OUT))
DOT_DIR=out/dot/valido

.PHONY: all antlr javac run runone dot clean

# Executa o ANTLR e o compilador Java
all: antlr javac
# Executa o ANTLR para compilar a gramática
antlr:
	$(ANTLR4) -no-listener -visitor -o $(GEN_PATH) $(LEXER_NAME) $(PARSER_NAME)
# Executa o javac para compilar os arquivos gerados
javac:
	@mkdir -p bin
	$(JAVAC) -d bin $(CLASS_PATH_OPTION) src/App.java src/ast/*.java src/checker/*.java src/typing/*.java $(GEN_PATH)/CLexer.java $(GEN_PATH)/CParser.java $(GEN_PATH)/CParserBaseVisitor.java $(GEN_PATH)/CParserVisitor.java
run: clean all
	rm -rf out
	for DIR in valido lexico sintatico semantico; do \
		mkdir -p out/$$DIR; \
		for FILE in in/$$DIR/*.c; do \
			[ -f "$$FILE" ] || continue; \
			BASENAME=$$(basename $$FILE); \
			echo "Processing $$DIR/$$BASENAME"; \
			$(JAVA) $(CLASS_PATH_OPTION) App $$FILE > out/$$DIR/$$BASENAME.out 2>&1; \
		done; \
	done
runone:
	cd $(GEN_PATH) && \
	$(GRUN) parser.$(GRAMMAR_NAME) $(INITIAL_RULE) -gui $(FILE)
# Gera a AST em DOT para um arquivo ou para todos os validos.
dot: all
	@if [ -n "$(FILE)" ]; then \
		$(JAVA) $(CLASS_PATH_OPTION) App $(FILE) --ast > /dev/null 2> $(DOT_OUT); \
		echo "DOT gerado em $(DOT_OUT)"; \
	else \
		rm -rf $(DOT_DIR); \
		mkdir -p $(DOT_DIR); \
		for FILE in in/valido/*.c; do \
			[ -f "$$FILE" ] || continue; \
			BASENAME=$$(basename "$$FILE" .c); \
			DOT_FILE="$(DOT_DIR)/$$BASENAME.dot"; \
			echo "Gerando $$DOT_FILE"; \
			$(JAVA) $(CLASS_PATH_OPTION) App "$$FILE" --ast > /dev/null 2> "$$DOT_FILE"; \
		done; \
	fi
# Remove os arquivos gerados pelo ANTLR
clean:
	@rm -rf $(GEN_PATH) bin out
