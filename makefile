# Comando do compilador Java
JAVAC=javac
# Comando da JVM
JAVA=java
# Caminho para o arquivo JAR do ANTLR
ANTLR_PATH=/Users/Arthur/Documents/UFES/26-1/Compiladores/Trabalho-Compiladores/tools/antlr-4.13.2-complete.jar
MARS_JAR=ast-example-expressions-minilang-codegen-mips/Mars4_5.jar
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
EXEC_OUT_DIR=out/exec
EXEC_EXPECTED_DIR=out_expected/exec
MIPS_OUT_DIR=out/mips
MIPS_EXPECTED_DIR=out_expected/mips

.PHONY: all antlr javac run runone dot exec test-exec mips mips-run test-mips clean

# Executa o ANTLR e o compilador Java
all: antlr javac
# Executa o ANTLR para compilar a gramática
antlr:
	$(ANTLR4) -no-listener -visitor -o $(GEN_PATH) $(LEXER_NAME) $(PARSER_NAME)
# Executa o javac para compilar os arquivos gerados
javac:
	@mkdir -p bin
	$(JAVAC) -d bin $(CLASS_PATH_OPTION) $(GEN_PATH)/CLexer.java $(GEN_PATH)/CParser.java $(GEN_PATH)/CParserBaseVisitor.java $(GEN_PATH)/CParserVisitor.java
	$(JAVAC) -d bin $(CLASS_PATH_OPTION) src/typing/*.java src/ast/*.java
	$(JAVAC) -d bin $(CLASS_PATH_OPTION) src/code/*.java
	$(JAVAC) -d bin $(CLASS_PATH_OPTION) src/mips/*.java
	$(JAVAC) -d bin $(CLASS_PATH_OPTION) src/checker/*.java src/App.java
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
# Executa a AST de um arquivo de entrada.
exec: all
	@if [ -z "$(FILE)" ]; then \
		echo "Uso: make exec FILE=in/valido/001.c"; \
		exit 1; \
	fi
	$(JAVA) $(CLASS_PATH_OPTION) App $(FILE) --run
# Executa os testes especificos da Entrega 06.
test-exec: all
	@rm -rf $(EXEC_OUT_DIR)
	@mkdir -p $(EXEC_OUT_DIR)
	@STATUS=0; \
	for FILE in in/exec/*.c; do \
		[ -f "$$FILE" ] || continue; \
		BASENAME=$$(basename "$$FILE" .c); \
		OUT_FILE="$(EXEC_OUT_DIR)/$$BASENAME.out"; \
		EXPECTED_FILE="$(EXEC_EXPECTED_DIR)/$$BASENAME.out"; \
		echo "Executing $$BASENAME"; \
		$(JAVA) $(CLASS_PATH_OPTION) App "$$FILE" --run > "$$OUT_FILE" 2>&1; \
		if [ -f "$$EXPECTED_FILE" ]; then \
			if ! diff -u "$$EXPECTED_FILE" "$$OUT_FILE"; then \
				STATUS=1; \
			fi; \
		else \
			echo "Expected output missing: $$EXPECTED_FILE"; \
			STATUS=1; \
		fi; \
	done; \
	exit $$STATUS
# Gera assembly MIPS para um arquivo de entrada.
mips: all
	@if [ -z "$(FILE)" ]; then \
		echo "Uso: make mips FILE=in/valido/001.c"; \
		exit 1; \
	fi
	@mkdir -p $(MIPS_OUT_DIR)
	@if [ -n "$(OUT)" ]; then \
		$(JAVA) $(CLASS_PATH_OPTION) App $(FILE) --mips > $(OUT); \
		echo "MIPS gerado em $(OUT)"; \
	else \
		BASENAME=$$(basename "$(FILE)" .c); \
		OUT_FILE="$(MIPS_OUT_DIR)/$$BASENAME.asm"; \
		$(JAVA) $(CLASS_PATH_OPTION) App $(FILE) --mips > "$$OUT_FILE"; \
		echo "MIPS gerado em $$OUT_FILE"; \
	fi
# Gera assembly MIPS e executa no MARS.
mips-run: all
	@if [ -z "$(FILE)" ]; then \
		echo "Uso: make mips-run FILE=in/valido/001.c"; \
		exit 1; \
	fi
	@mkdir -p $(MIPS_OUT_DIR)
	@BASENAME=$$(basename "$(FILE)" .c); \
	ASM_FILE="$(MIPS_OUT_DIR)/$$BASENAME.asm"; \
	$(JAVA) $(CLASS_PATH_OPTION) App $(FILE) --mips > "$$ASM_FILE"; \
	$(JAVA) -jar $(MARS_JAR) nc "$$ASM_FILE"
# Executa os testes especificos da Entrega 07 no MARS.
test-mips: all
	@rm -rf $(MIPS_OUT_DIR)
	@mkdir -p $(MIPS_OUT_DIR)
	@STATUS=0; \
	for FILE in in/mips/*.c; do \
		[ -f "$$FILE" ] || continue; \
		BASENAME=$$(basename "$$FILE" .c); \
		ASM_FILE="$(MIPS_OUT_DIR)/$$BASENAME.asm"; \
		OUT_FILE="$(MIPS_OUT_DIR)/$$BASENAME.out"; \
		RAW_OUT_FILE="$(MIPS_OUT_DIR)/$$BASENAME.raw.out"; \
		EXPECTED_FILE="$(MIPS_EXPECTED_DIR)/$$BASENAME.out"; \
		echo "Compiling $$BASENAME"; \
		$(JAVA) $(CLASS_PATH_OPTION) App "$$FILE" --mips > "$$ASM_FILE"; \
		echo "Running $$BASENAME"; \
		$(JAVA) -jar $(MARS_JAR) nc "$$ASM_FILE" > "$$RAW_OUT_FILE" 2>&1; \
		sed '$${/^$$/d;}' "$$RAW_OUT_FILE" > "$$OUT_FILE"; \
		rm -f "$$RAW_OUT_FILE"; \
		if [ -f "$$EXPECTED_FILE" ]; then \
			if ! diff -u "$$EXPECTED_FILE" "$$OUT_FILE"; then \
				STATUS=1; \
			fi; \
		else \
			echo "Expected output missing: $$EXPECTED_FILE"; \
			STATUS=1; \
		fi; \
	done; \
	exit $$STATUS
# Remove os arquivos gerados pelo ANTLR
clean:
	@rm -rf $(GEN_PATH) bin out
