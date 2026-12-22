# Sindarin para Arduino Mega 2560 • Etapa 5

Amanda e Arthur • Compiladores • IFF

Esta pasta reúne as etapas 1 a 5. O exemplo da seção 25 passa pelas análises léxica, sintática e semântica. O comando ir emite instruções intermediárias com temporários e saltos. A geração de Arduino C++ pertence à etapa 6.

## Compilar após clonar pelo GitHub

Quem clona o repositório não recebe o sindarin.jar, porque ele fica fora do Git. Na pasta do pom.xml, use JDK 17 ou superior e Maven 3.9. A primeira compilação precisa das dependências do Maven Central. O Maven executa a suíte automaticamente.

~~~powershell
mvn clean package
java -jar target/sindarin-1.0.jar simbolos exemplos/completo-secao25.sind
java -jar target/sindarin-1.0.jar semantica exemplos/completo-secao25.sind
java -jar target/sindarin-1.0.jar ir exemplos/completo-secao25.sind
java -cp target/sindarin-1.0.jar sindarin.TesteRunner tests
~~~

Depois de alterar os fontes, rode mvn clean package de novo para gerar o JAR atualizado em target.

## Executar o ZIP no Windows

Extraia o ZIP inteiro. Na pasta que contém sindarin.jar, abra o PowerShell. Basta Java 17 ou superior. O JAR já contém o runtime do ANTLR.

~~~powershell
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8
java -version
java -jar sindarin.jar semantica exemplos/completo-secao25.sind
java -jar sindarin.jar simbolos exemplos/completo-secao25.sind
java -jar sindarin.jar ir exemplos/completo-secao25.sind
java -jar sindarin.jar ir exemplos/desvios.sind
java -jar sindarin.jar ir exemplos/ordem.sind
java -cp sindarin.jar sindarin.TesteRunner tests
~~~

A suíte deve informar 233 de 233 testes aprovados. Para ver um erro semântico, execute os dois comandos abaixo. O primeiro aceita a sintaxe e o segundo aponta a soma 255 + 1 fora da faixa de 8 bits sem sinal.

~~~powershell
java -jar sindarin.jar check tests/4-semantica/invalidos/12-faixa.sind
java -jar sindarin.jar semantica tests/4-semantica/invalidos/12-faixa.sind
~~~

Os comandos tokens, parse, parse com --lisp após o arquivo, ast e check mantêm o comportamento anterior. Consulte $LASTEXITCODE logo após executar. O valor 0 indica sucesso, 1 indica erro no programa e 2 indica falha de leitura ou uso incorreto.

## Arquivos e integração

- RELATORIO.txt relaciona as regras, o código e os testes. Os resultados por arquivo estão em tests/resultados.txt.
- tests/evidencias/semantica contém a tabela da seção 25, os limites numéricos e os diagnósticos. Veja também tests/evidencias/ir para os seis exemplos de saída.
- Para integrar ao Git, use os fontes, gramáticas, exemplos, documentação, pom.xml, testes e arquivos de configuração. Preserve .gitattributes para evitar mudanças nos testes com quebras de linha especiais.
- O JAR da raiz é exclusivo da distribuição. Deixe target, arquivos ZIP e JAR fora do Git. Compare as alterações com a versão atual da dupla antes de integrar. Cada pasta funciona sozinha.

