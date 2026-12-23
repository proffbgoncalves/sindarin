package sindarin;

import static sindarin.AnalisadorSemantico.*;
import static sindarin.Tipo.*;

import java.util.*;

/** IR de três endereços com temporários tipados, saltos explícitos e posições de origem. */
final class Representacao {
  private final AnalisadorSemantico analise;
  private final StringBuilder saida = new StringBuilder();
  private final Deque<Laco> lacos = new ArrayDeque<>();
  private int temporarios, rotulos;

  private record Laco(String proximo, String fim) {}

  private Representacao(AnalisadorSemantico a) {
    analise = a;
  }

  static String gerar(NoAst raiz, AnalisadorSemantico a) {
    var ir = new Representacao(a);
    ir.programa(raiz);
    return ir.saida.toString();
  }

  private void emitir(NoAst n, String instrucao) {
    saida
        .append("  ")
        .append(instrucao)
        .append("  @")
        .append(n.linha())
        .append(':')
        .append(n.coluna())
        .append('\n');
  }

  private String simbolo(NoAst n) {
    var s = analise.tabela.vinculos.get(n);
    return s.id() + "(" + s.nome().texto() + ")";
  }

  private String novo() {
    return "t" + (++temporarios);
  }

  private String rotulo(String nome) {
    return "L" + (++rotulos) + "_" + nome;
  }

  private void marcar(String l) {
    saida.append(l).append(":\n");
  }

  private String gravar(NoAst n, String valor) {
    String tmp = novo();
    emitir(n, tmp + " : " + analise.valores.get(n).tipo() + " = " + valor);
    return tmp;
  }

  private void verificar(NoAst n, String dados) {
    String codigos = analise.guardas.get(n);
    if (codigos != null)
      for (String codigo : codigos.split(" ")) emitir(n, "verificar " + codigo + " " + dados);
  }

  private void programa(NoAst raiz) {
    marcar("globais");
    for (var n : raiz.filhos()) if (eh(n, "Global") || eh(n, "Constante")) comando(n);
    marcar("configuracao");
    for (var r : f(raiz, 0).filhos()) {
      var s = analise.tabela.vinculos.get(f(r, 1));
      emitir(
          r,
          "configurar "
              + simbolo(f(r, 1))
              + " "
              + s.tipo()
              + " D"
              + s.pino()
              + (s.valor() == null ? "" : " inicial=" + s.valor()));
    }
    emitir(raiz, "executar minui uma_vez");
    emitir(raiz, "executar cor repetir");
    for (var n : raiz.filhos()) {
      if (eh(n, "Funcao")) {
        marcar("funcao " + simbolo(f(n, 1)) + " -> " + tipo(f(n, 0)));
        for (var p : parametros(n)) {
          Tipo t = tipo(f(p, 0));
          emitir(
              p, (t.recurso() ? "referencia " : "parametro_valor ") + simbolo(f(p, 1)) + " : " + t);
        }
        comando(fim(n));
        if (tipo(f(n, 0)).equals(V)) emitir(n, "retornar");
        emitir(n, "fim_funcao");
      } else if (eh(n, "Inicializacao") || eh(n, "Ciclo")) {
        marcar(eh(n, "Ciclo") ? "cor" : "minui");
        comando(f(n, 0));
        emitir(n, "retornar");
        emitir(n, "fim_funcao");
      }
    }
  }

  private String indice(NoAst n) {
    String i = expr(fim(n));
    var s = analise.tabela.vinculos.get(f(n, 0));
    verificar(n, i + " limite=" + s.tipo().tamanho());
    return simbolo(f(n, 0)) + "[" + i + "]";
  }

  private String expr(NoAst n) {
    var v = analise.valores.get(n);
    String op = texto(n);
    switch (n.classe()) {
      case "Nome":
        return v.tipo().recurso()
            ? "&" + simbolo(n)
            : gravar(n, (v.tipo().vetor() ? "copiar " : "ler ") + simbolo(n));
      case "Acesso":
        return gravar(n, "ler " + indice(n));
      case "LerSerial", "Relogio":
        return gravar(n, n.classe());
      case "LerDigital", "LerAnalogico":
        return gravar(n, n.classe() + " " + simbolo(f(n, 0)));
      case "Chamada", "Lista":
        {
          int pos = eh(n, "Lista") ? 0 : 1;
          var args = new ArrayList<String>();
          if (n.filhos().size() > pos) for (var arg : f(n, pos).filhos()) args.add(expr(arg));
          String acao =
              (pos == 0 ? "vetor" : "chamar " + simbolo(f(n, 0)))
                  + "("
                  + String.join(", ", args)
                  + ")";
          if (v.tipo().equals(V)) {
            emitir(n, acao);
            return "";
          }
          return gravar(n, acao);
        }
      case "Binaria":
        {
          String a = expr(f(n, 0));
          if (op.equals("a") || op.equals("egor")) {
            String l = rotulo("curto"), tmp = gravar(n, a);
            emitir(n, (op.equals("a") ? "se_falso " : "se_verdadeiro ") + a + " ir " + l);
            String b = expr(fim(n));
            emitir(n, tmp + " = " + b);
            marcar(l);
            return tmp;
          }
          String b = expr(fim(n));
          if (analise.valores.get(f(n, 0)).tipo().equals(H)) op = "diferenca_mod_2^32";
          verificar(n, op + " " + a + " " + b + " em " + v.tipo());
          return gravar(n, op + " " + a + " " + b);
        }
      case "Bits", "Conversao", "Unaria":
        {
          if (eh(n, "Unaria") && op.equals("-") && eh(fim(n), "Inteiro"))
            return gravar(n, "literal " + v.dado());
          var args = new ArrayList<String>();
          for (var c : n.filhos()) if (!eh(c, "Largura")) args.add(expr(c));
          String operacao = (eh(n, "Conversao") ? "converter" : op) + " " + String.join(" ", args);
          verificar(n, operacao + " em " + v.tipo());
          return gravar(n, operacao);
        }
      default:
        return gravar(n, "literal " + v.dado());
    }
  }

  private void comando(NoAst n) {
    var filhos = n.filhos();
    NoAst x = filhos.isEmpty() ? null : f(n, 0);
    switch (n.classe()) {
      case "Bloco" -> filhos.forEach(this::comando);
      case "Constante", "Global", "Local" -> {
        String nome = simbolo(f(n, 1));
        emitir(n, n.classe() + " " + nome + " : " + tipo(x));
        if (filhos.size() == 3) emitir(n, "guardar " + nome + " <- " + expr(fim(n)));
      }
      case "Atribuicao" -> {
        String destino = eh(x, "Nome") ? simbolo(x) : indice(x);
        String valor = expr(fim(n));
        emitir(n, "guardar " + destino + " <- " + valor);
      }
      case "ChamadaComando" -> expr(x);
      case "Retorno" -> emitir(n, x == null ? "retornar" : "retornar " + expr(x));
      case "IniciarSerial" -> emitir(n, "serial " + numeral(x));
      case "Imprimir", "ImprimirLinha", "Esperar", "EnviarByte" ->
          emitir(n, n.classe() + " " + expr(x));
      case "EscritaDigital", "EscritaPWM" ->
          emitir(n, n.classe() + " " + simbolo(x) + " " + expr(fim(n)));
      case "Se" -> {
        boolean presenca = eh(f(n, 1), "Presenca");
        String v = expr(x), nao = rotulo("senao"), fimSe = rotulo("fim_se");
        emitir(n, (presenca ? "se_ausente " : "se_falso ") + v + " ir " + nao);
        if (presenca) emitir(n, "extrair_byte " + simbolo(f(f(n, 1), 0)) + " <- " + v);
        comando(f(n, presenca ? 2 : 1));
        emitir(n, "ir " + fimSe);
        marcar(nao);
        if (eh(fim(n), "Senao")) comando(f(fim(n), 0));
        marcar(fimSe);
      }
      case "Selecao" -> {
        String valor = expr(x), saida = rotulo("fim_selecao");
        for (var c : filhos.subList(1, filhos.size())) {
          if (eh(c, "Padrao")) comando(fim(c));
          else {
            String proximo = rotulo("outro_caso");
            emitir(
                c,
                "se_diferente "
                    + valor
                    + " "
                    + analise.valores.get(f(c, 0)).dado()
                    + " ir "
                    + proximo);
            comando(fim(c));
            emitir(c, "ir " + saida);
            marcar(proximo);
          }
        }
        marcar(saida);
      }
      case "Interromper" -> emitir(n, "ir " + lacos.peek().fim());
      case "Continuar" -> emitir(n, "ir " + lacos.peek().proximo());
      case "Enquanto", "FacaEnquanto", "Para", "Repetir" -> laco(n);
      default -> throw new IllegalStateException(n.classe());
    }
  }

  private void laco(NoAst n) {
    String teste = rotulo("teste"), saida = rotulo("fim_laco");
    String passo =
        switch (n.classe()) {
          case "Para" -> rotulo("atualizacao");
          case "Repetir" -> rotulo("decremento");
          default -> teste;
        };
    lacos.push(new Laco(passo, saida));
    if (eh(n, "FacaEnquanto")) {
      String corpo = rotulo("corpo");
      marcar(corpo);
      comando(f(n, 0));
      marcar(teste);
      emitir(n, "se_verdadeiro " + expr(fim(n)) + " ir " + corpo);
    } else {
      String contador = null;
      NoAst cond = null, atualizacao = null;
      if (eh(n, "Repetir")) {
        var x = f(n, 0);
        String v = expr(x);
        if (analise.guardas.containsKey(n)) emitir(x, "verificar R-COUNT " + v);
        contador = novo();
        emitir(n, contador + " : uint32 = " + v);
      } else if (eh(n, "Enquanto")) cond = f(n, 0);
      else
        for (var c : n.filhos())
          switch (c.classe()) {
            case "Inicio" -> comando(f(c, 0));
            case "Condicao" -> cond = f(c, 0);
            case "Passo" -> atualizacao = f(c, 0);
          }
      marcar(teste);
      if (contador != null) emitir(n, "se_zero " + contador + " ir " + saida);
      if (cond != null) emitir(n, "se_falso " + expr(cond) + " ir " + saida);
      comando(fim(n));
      if (!passo.equals(teste)) marcar(passo);
      if (atualizacao != null) comando(atualizacao);
      if (contador != null) emitir(n, contador + " = - " + contador + " 1");
      emitir(n, "ir " + teste);
    }
    marcar(saida);
    lacos.pop();
  }
}
