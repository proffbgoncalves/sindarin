# Compilador Sindarin para Arduino Mega 2560

Projeto de Compiladores do IFF • Amanda e Arthur • Prof. Fabrício

Esta branch reúne o analisador léxico e o analisador sintático. O compilador reconhece arquivos Sindarin em UTF-8 e permite inspecionar os tokens e a árvore sintática concreta. A geração de código para Arduino faz parte de uma etapa posterior.

## Compilação a partir do GitHub

Abra o terminal na pasta que contém o arquivo `pom.xml`. Use JDK 17 ou superior e Maven 3.9. A primeira compilação baixa as dependências do Maven Central. O JAR é gerado localmente.

```text
java -version
javac -version
mvn -version
mvn clean package
```

O Maven gera os analisadores com ANTLR 4.13.2 e executa 87 testes. Verifique se aparecem `RESUMO: 87 de 87 testes passaram.` e `BUILD SUCCESS`.

## Execução

No Windows PowerShell, se os acentos aparecerem incorretos, execute na mesma janela

```powershell
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8
```

Para listar tokens, imprimir a árvore e conferir o exemplo da seção 25, execute

```text
java -jar target/sindarin-1.0.jar tokens exemplos/ola.sind
java -jar target/sindarin-1.0.jar parse exemplos/ola.sind
java -jar target/sindarin-1.0.jar check exemplos/completo-secao25.sind
```

O último comando deve reconhecer 198 tokens. A aprovação em `check` cobre o léxico e a sintaxe. A análise de tipos e escopos ficará para a etapa 4.

## Testes

```text
java -cp target/sindarin-1.0.jar sindarin.TesteRunner tests/1-lexer
java -cp target/sindarin-1.0.jar sindarin.TesteRunner tests/2-parser
java -cp target/sindarin-1.0.jar sindarin.TesteRunner tests
```

A suíte do lexer tem 36 casos. A do parser tem 51, incluindo um erro léxico que impede a execução do parser. Os arquivos inválidos verificam se a fase e a posição do primeiro erro coincidem com o esperado.

- [Relatório das etapas 1 e 2](RELATORIO.txt)
- [Resultados por teste](tests/resultados.txt)
- [Capturas e árvores do ANTLR Lab](tests/evidencias/ANTLR-Lab)
- [Gramáticas](grammar)

## Organização da dupla

Cada etapa tem uma issue e uma branch. O outro integrante revisa o Pull Request antes da integração na `main`. Para iniciar uma etapa nova, use a versão integrada da etapa anterior. Mantenha JARs, ZIPs, dependências e diretórios de compilação fora do repositório.
