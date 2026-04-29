# Comando do compilador Java
JAVAC=javac
# Comando da JVM
JAVA=java
# Caminho para o arquivo JAR do ANTLR
ANTLR_PATH=/Users/Arthur/Desktop/Compiladores/Trabalho-Compiladores/tools/antlr-4.13.2-complete.jar
# Opção de configuração do CLASSPATH para o ambiente Java
CLASS_PATH_OPTION=-cp .:$(ANTLR_PATH)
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
GEN_PATH=gen
# Diretório de entrada contendo os arquivos de teste
IN_DIR=../in
# Diretório de saída para os arquivos de teste processados contendo os tokens identificados para cada arquivo de teste
OUT_DIR=../out

# Executa o ANTLR e o compilador Java
all: antlr javac
# Executa o ANTLR para compilar a gramática
antlr:
	$(ANTLR4) -no-listener  -o $(GEN_PATH) $(LEXER_NAME) $(PARSER_NAME)
# Executa o javac para compilar os arquivos gerados
javac:
	$(JAVAC) $(CLASS_PATH_OPTION) $(GEN_PATH)/*.java
run:
	mkdir -p out
	cd $(GEN_PATH) && \
	for FILE in $(IN_DIR)/*; do \
		BASENAME=$$(basename $$FILE); \
		echo "Processing $$BASENAME"; \
		$(GRUN) $(GRAMMAR_NAME) $(INITIAL_RULE) -tree $$FILE > $(OUT_DIR)/$$BASENAME.tokens 2>&1; \
	done
runone:
	cd $(GEN_PATH) && \
	$(GRUN) $(GRAMMAR_NAME) $(INITIAL_RULE) -gui $(FILE)
# Remove os arquivos gerados pelo ANTLR
clean:
	@rm -rf $(GEN_PATH)