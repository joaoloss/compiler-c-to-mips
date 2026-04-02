# Compilador C to MIPS

Projeto acadêmico para análise léxica de código C usando ANTLR 4.13.2 como ferramenta de geração automática de scanner a partir da especificação dos tokens e suas expressões.

## Visão técnica

- Gramática léxica em `c_grammar.g`.
- Código gerado pelo ANTLR em `lexer/`.
- Casos de teste de entrada em `in/*.c`.
- Saída de tokens em `out/*.tokens`.

## Pré-requisitos

- Java JDK (com `java` e `javac` no PATH).
- `make`.
- ANTLR 4.13.2 (`antlr-4.13.2-complete.jar`) em `tools/`.

Obs.: [Link direto de download para o ANTLR 4.13.2](https://www.antlr.org/download/antlr-4.13.2-complete.jar)

## Build e execução

1. Alterar a variável `ANTLR_PATH` do `makefile` para o caminho absoluto do `antlr-4.13.2-complete.jar`.

2. Gerar lexer e compilar classes Java:

```bash
make
```

3. Processar arquivos em `in/` e gerar tokens em `out/`:

```bash
make run
```

4. Para limpar artefatos gerados:

```bash
make clean
```