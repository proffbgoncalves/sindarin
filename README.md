# Sindarin para Arduino Mega 2560 • Etapa 3

Amanda e Arthur • Compiladores • IFF

Entrega cumulativa das etapas 1 a 3. O programa lê fontes Sindarin em UTF-8 e mostra tokens, árvore concreta e AST. Não verifica os tipos, não gera Arduino C++ e não exige placa.

## Compilação a partir do GitHub

Abra o terminal na pasta que contém o arquivo `pom.xml`. Use JDK 17 ou superior e Maven 3.9. A primeira compilação baixa as dependências do Maven Central. O JAR é gerado localmente.

    mvn clean package
    java -jar target/sindarin-1.0.jar ast exemplos/demonstracao.sind

## Execução com o ZIP de entrega

Extraia todo o ZIP e abra o terminal na pasta que contém sindarin.jar. É suficiente ter Java 17 ou superior no PATH. No PowerShell, use `chcp 65001` se o terminal exibir acentos incorretamente.

```text
java -version
java -jar sindarin.jar check exemplos/completo-secao25.sind
java -jar sindarin.jar tokens exemplos/ola.sind
java -jar sindarin.jar parse exemplos/demonstracao.sind --lisp
java -jar sindarin.jar ast exemplos/demonstracao.sind
java -cp sindarin.jar sindarin.TesteRunner tests
```

O primeiro check deve informar OK. O último comando deve terminar em `RESUMO: 97 de 97 testes passaram.` A execução pelo JAR não requer internet. Para salvar a árvore em UTF-8 no Prompt de Comando (cmd) ou Bash, use `java -jar sindarin.jar ast exemplos/demonstracao.sind > arvore.txt`.

## Conferir dois erros intencionais

```text
java -jar sindarin.jar check tests/1-lexer/invalidos/01-binario-invalido.sind
java -jar sindarin.jar check tests/2-parser/invalidos/01-falta-ponto-e-virgula.sind
```

O primeiro arquivo contém 0b102. No segundo, o parser encontra a chave de fechamento em 8:1 quando esperava o ponto e vírgula. O código de saída é 0 para sucesso, 1 para erro léxico ou sintático e 2 para uso ou leitura inválida. Confira com `$LASTEXITCODE` no PowerShell ou `echo $?` no Bash.

## Recompilar pelo código-fonte

Use JDK 17 ou superior. Confira `javac -version`. Os scripts usam o ANTLR 4.13.2 incluído em lib e geram os arquivos em build. Eles substituem o conteúdo de build a cada compilação.

No PowerShell, na raiz do projeto

```powershell
.\scripts\build.bat
.\scripts\test.bat
.\scripts\run.bat ast exemplos\demonstracao.sind
```

No Bash

```bash
bash scripts/build.sh
bash scripts/test.sh
bash scripts/run.sh ast exemplos/demonstracao.sind
```

Com Maven 3.9 e acesso ao Maven Central na primeira execução

```text
mvn clean package
java -jar target/sindarin-1.0.jar ast exemplos/demonstracao.sind
```

A compilação Maven usa grammar e src, gera os visitantes, executa a suíte na fase test e empacota as dependências. Após editar fontes, use o JAR de target ou os scripts recompilados. O sindarin.jar da raiz é a versão pré-compilada da entrega.

## Arquivos para a apresentação

- RELATORIO.txt explica as regras e relaciona os testes às seções do PDF.
- tests/resultados.txt registra objetivo, expectativa e observação por arquivo.
- tests/evidencias contém tokens, erros, árvores textuais e capturas locais do ANTLR Lab. Abra o SVG no navegador e amplie os ramos extensos.
- grammar contém as duas gramáticas. src/sindarin contém a implementação Java.
- Os arquivos .sind incluem casos com CR, BOM, NUL e acentos decompostos. Preserve os bytes dos testes.

## Demonstração em sala

Abra exemplos/demonstracao.sind. Compare os arquivos demonstracao-parse.txt e demonstracao-ast.txt em tests/evidencias. No segundo, procure Binaria +, Repetir e Chamada. A seção 3 do relatório explica cada nó. Para ver o exemplo completo do professor, execute `java -jar sindarin.jar ast exemplos/completo-secao25.sind`.

## Organização da dupla

Cada etapa tem uma issue e uma branch. O outro integrante revisa o Pull Request antes da integração na `main`. Para iniciar uma etapa nova, use a versão integrada da etapa anterior. Mantenha JARs, ZIPs, dependências e diretórios de compilação fora do repositório.
