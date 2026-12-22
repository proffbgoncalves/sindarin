package sindarin;

import static sindarin.AnalisadorSemantico.exigir;

import java.util.*;

final class TabelaSimbolos {
  record Simbolo(
      String id,
      NoAst nome,
      String categoria,
      Tipo tipo,
      int escopo,
      boolean mutavel,
      Object valor,
      List<Tipo> parametros,
      Integer pino) {}

  private final List<Simbolo> todos = new ArrayList<>();
  private final Deque<Map<String, Simbolo>> niveis = new ArrayDeque<>();
  private final Deque<Integer> escopos = new ArrayDeque<>();
  private int ultimo;
  final Map<NoAst, Simbolo> vinculos = new IdentityHashMap<>();

  TabelaSimbolos() {
    abrir();
  }

  void abrir() {
    niveis.push(new LinkedHashMap<>());
    escopos.push(++ultimo);
  }

  void fechar() {
    niveis.pop();
    escopos.pop();
  }

  private Simbolo buscar(NoAst n) {
    for (var nivel : niveis) {
      var s = nivel.get(n.nomeCanonico());
      if (s != null) return s;
    }
    return null;
  }

  Simbolo resolver(NoAst n) {
    var s = buscar(n);
    exigir(s != null, n, "N-NOME", "nome não declarado: " + n.texto());
    vinculos.put(n, s);
    return s;
  }

  Simbolo declarar(
      NoAst n,
      String categoria,
      Tipo t,
      boolean mutavel,
      Object valor,
      List<Tipo> params,
      Integer pino) {
    var anterior = buscar(n);
    if (anterior != null)
      exigir(
          false,
          n,
          anterior.escopo == escopos.peek() ? "N-DUP" : "N-SOMBRA",
          "nome já visível: " + n.texto() + " (linha " + anterior.nome.linha() + ")");
    var s =
        new Simbolo(
            "s" + (todos.size() + 1),
            n,
            categoria,
            t,
            escopos.peek(),
            mutavel,
            valor,
            List.copyOf(params),
            pino);
    niveis.peek().put(n.nomeCanonico(), s);
    todos.add(s);
    vinculos.put(n, s);
    return s;
  }

  String exibir() {
    var b =
        new StringBuilder(
            "ID | escopo | nome | NFC | categoria | tipo | mutável | posição | detalhes\n");
    for (var s : todos)
      b.append(
              String.join(
                  " | ",
                  s.id,
                  "E" + s.escopo,
                  s.nome.texto(),
                  s.nome.nomeCanonico(),
                  s.categoria,
                  s.tipo.toString(),
                  s.mutavel ? "sim" : "não",
                  s.nome.linha() + ":" + s.nome.coluna(),
                  s.pino != null
                      ? "D" + s.pino + (s.valor != null ? " inicial=" + s.valor : "")
                      : s.categoria.equals("Funcao")
                          ? "parâmetros=" + s.parametros
                          : Objects.toString(s.valor, "")))
          .append('\n');
    return b.toString();
  }
}
