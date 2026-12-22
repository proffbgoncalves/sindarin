package sindarin;

import static java.math.BigInteger.*;
import static sindarin.Tipo.*;

import java.math.*;
import java.util.*;

/** Uma instância por arquivo. As anotações são externas para preservar a AST original. */
final class AnalisadorSemantico {
  record Valor(Tipo tipo, Object dado) {
    BigInteger z() {
      return (BigInteger) dado;
    }

    float real() {
      return (Float) dado;
    }

    boolean fixo() {
      return dado != null;
    }
  }

  final TabelaSimbolos tabela = new TabelaSimbolos();
  final Map<NoAst, Valor> valores = new IdentityHashMap<>();
  final Map<NoAst, String> guardas = new IdentityHashMap<>();
  private final Set<Integer> pinos = new HashSet<>();
  private final Set<String> pendentes = new LinkedHashSet<>();
  private final Map<String, List<NoAst>> chamadas = new LinkedHashMap<>();
  private final List<NoAst> seriais = new ArrayList<>();
  private String rotina;
  private Tipo retorno = V;
  private int lacos;
  private boolean inicializando;

  static class Falha extends RuntimeException {
    final Diagnostico erro;

    Falha(NoAst n, String codigo, String msg) {
      super(codigo + " " + msg);
      erro = new Diagnostico(Diagnostico.SEMANTICO, n.linha(), n.coluna(), getMessage());
    }
  }

  static void exigir(boolean ok, NoAst n, String codigo, String msg) {
    if (!ok) throw new Falha(n, codigo, msg);
  }

  static NoAst f(NoAst n, int i) {
    return n.filhos().get(i);
  }

  static NoAst fim(NoAst n) {
    return f(n, n.filhos().size() - 1);
  }

  static boolean eh(NoAst n, String classe) {
    return n.classe().equals(classe);
  }

  static String texto(NoAst n) {
    return SindarinLexerNfc.nfc(n.texto());
  }

  static BigInteger numeral(NoAst n) {
    String s = n.texto();
    return s.startsWith("0x")
        ? new BigInteger(s.substring(2), 16)
        : s.startsWith("0b") ? new BigInteger(s.substring(2), 2) : new BigInteger(s);
  }

  static Tipo tipo(NoAst n) {
    if (eh(n, "TipoVetor")) {
      Tipo t = tipo(f(n, 0));
      BigInteger k = numeral(f(n, 1));
      exigir(t.numero() || t.equals(B) || t.equals(L), n, "V-TIPO", "elemento inválido: " + t);
      exigir(
          k.signum() > 0 && k.compareTo(valueOf(256)) <= 0,
          f(n, 1),
          "V-TAM",
          "comprimento deve ser de 1 a 256");
      return new Tipo(t.nome(), t.largura(), k.intValue());
    }
    String nome = texto(n);
    if (nome.equals("aur") && !n.filhos().isEmpty()) return H;
    if (nome.startsWith("nedia") || eh(n, "Bits")) {
      int w = nome.equals("nedia") ? 32 : 8;
      if (!n.filhos().isEmpty() && eh(f(n, 0), "Largura")) {
        var z = numeral(f(n, 0));
        exigir(
            Set.of(valueOf(8), valueOf(16), valueOf(32)).contains(z),
            f(n, 0),
            "I-WIDTH",
            "largura deve ser 8, 16 ou 32");
        w = z.intValue();
      }
      return new Tipo(eh(n, "Bits") ? "nedia_min" : nome, w, 0);
    }
    return new Tipo(nome);
  }

  List<Diagnostico> analisar(NoAst raiz) {
    try {
      var itens = raiz.filhos();
      NoAst setup = f(itens.get(itens.size() - 2), 0);
      serial(raiz);
      if (!seriais.isEmpty()) {
        var s = seriais.get(0);
        exigir(
            seriais.stream().filter(c -> eh(c, "IniciarSerial")).count() == 1
                && eh(s, "IniciarSerial")
                && !setup.filhos().isEmpty()
                && f(setup, 0) == s,
            s,
            "S-INICIO",
            "minui_peth deve ocorrer uma vez no início de minui");
        exigir(
            Set.of("9600", "19200", "38400", "57600", "115200")
                .contains(numeral(f(s, 0)).toString()),
            f(s, 0),
            "S-TAXA",
            "taxa serial inválida");
        pinos.add(0);
        pinos.add(1);
      }
      for (var r : f(raiz, 0).filhos()) recurso(r);
      for (var n : itens)
        if (eh(n, "Funcao")) {
          Tipo t = tipo(f(n, 0));
          exigir(!t.equals(P), n, "F-TIPO", "retorno textual proibido");
          var tipos = new ArrayList<Tipo>();
          for (var p : parametros(n)) {
            Tipo a = tipo(f(p, 0));
            exigir(!a.equals(V) && !a.equals(P), p, "F-TIPO", "parâmetro inválido: " + a);
            tipos.add(a);
          }
          tabela.declarar(f(n, 1), "Funcao", t, false, null, tipos, null);
          chamadas.put(f(n, 1).nomeCanonico(), new ArrayList<>());
        }
      for (var n : itens) if (eh(n, "Global") || eh(n, "Constante")) declarar(n, true);
      for (var n : itens)
        if (eh(n, "Funcao")) {
          rotina = f(n, 1).nomeCanonico();
          retorno = tipo(f(n, 0));
          tabela.abrir();
          for (var p : parametros(n)) {
            Tipo t = tipo(f(p, 0));
            tabela.declarar(f(p, 1), "Parametro", t, !t.recurso(), null, List.of(), null);
          }
          boolean termina = sequencia(fim(n));
          exigir(
              retorno.equals(V) || termina, f(n, 1), "F-FLUXO", "falta retorno em algum caminho");
          tabela.fechar();
        }
      var visitados = new HashSet<String>();
      for (String nome : chamadas.keySet()) ciclos(nome, new HashSet<>(), visitados);
      rotina = null;
      retorno = V;
      tabela.abrir();
      for (var c : setup.filhos()) {
        if (!pendentes.isEmpty() && !eh(c, "IniciarSerial")) {
          exigir(
              eh(c, "Atribuicao")
                  && eh(f(c, 0), "Nome")
                  && pendentes.contains(f(c, 0).nomeCanonico()),
              c,
              "T-INICIO",
              "inicialize primeiro " + pendentes);
          inicializando = true;
          comando(c);
          inicializando = false;
          pendentes.remove(f(c, 0).nomeCanonico());
        } else comando(c);
      }
      exigir(pendentes.isEmpty(), setup, "T-INICIO", "instantes sem inicialização: " + pendentes);
      tabela.fechar();
      bloco(f(fim(raiz), 0));
      return List.of();
    } catch (Falha e) {
      return List.of(e.erro);
    }
  }

  static List<NoAst> parametros(NoAst n) {
    return n.filhos().size() == 4 ? f(n, 2).filhos() : List.of();
  }

  private void serial(NoAst n) {
    if (eh(n, "IniciarSerial")) seriais.add(0, n);
    else if (Set.of("LerSerial", "Imprimir", "ImprimirLinha", "EnviarByte").contains(n.classe())
        && seriais.isEmpty()) seriais.add(n);
    for (var c : n.filhos()) serial(c);
  }

  private void ciclos(String nome, Set<String> pilha, Set<String> prontos) {
    if (prontos.contains(nome)) return;
    pilha.add(nome);
    for (var n : chamadas.get(nome)) {
      exigir(!pilha.contains(n.nomeCanonico()), n, "F-CICLO", "recursão por " + n.texto());
      ciclos(n.nomeCanonico(), pilha, prontos);
    }
    pilha.remove(nome);
    prontos.add(nome);
  }

  private void recurso(NoAst n) {
    Tipo t = tipo(f(n, 0));
    NoAst p = f(n, 2);
    boolean adc = t.nome().equals("nen_cen"),
        pwm = t.nome().equals("nen_caro"),
        saida = pwm || t.nome().equals("ceber_caro");
    exigir(
        texto(p).equals(adc ? "ceber_nen" : "ceber"),
        p,
        "P-TIPO",
        "construtor incompatível com " + t);
    var z = numeral(f(p, 0));
    exigir(z.compareTo(valueOf(adc ? 15 : 69)) <= 0, p, "P-FAIXA", "pino ou canal fora da faixa");
    int k = z.intValue() + (adc ? 54 : 0);
    exigir(!pwm || k >= 2 && k <= 13 || k >= 44 && k <= 46, p, "P-PWM", "pino sem PWM");
    exigir(pinos.add(k), p, "P-CONFLITO", "pino físico D" + k + " ocupado ou reservado");
    exigir(
        saida == (n.filhos().size() == 4), n, "P-INICIAL", "somente saídas exigem valor inicial");
    Object inicial = null;
    if (saida) {
      inicial = expr(fim(n), pwm ? U : L).dado();
      exigir(inicial != null, fim(n), "P-INICIAL", "esperada expressão constante fechada");
    }
    tabela.declarar(f(n, 1), "Recurso", t, false, inicial, List.of(), k);
  }

  private void declarar(NoAst n, boolean global) {
    Tipo t = tipo(f(n, 0));
    boolean constante = eh(n, "Constante");
    exigir(
        !t.equals(V) && (!t.equals(P) || constante) && (!t.equals(O) || !global && !constante),
        n,
        "D-TIPO",
        "declaração inválida de " + t);
    Object valor = null;
    if (global && t.equals(H) && !constante) {
      exigir(n.filhos().size() == 2, n, "T-INICIO", "instante global exige atribuição em minui");
      pendentes.add(f(n, 1).nomeCanonico());
    } else {
      exigir(n.filhos().size() == 3, n, "D-INICIO", "falta inicializador");
      if (constante && t.vetor())
        exigir(eh(fim(n), "Lista"), fim(n), "V-LISTA", "vetor constante exige lista");
      valor = expr(fim(n), t).dado();
      exigir(
          !(constante || global) || valor != null,
          fim(n),
          "D-CONST",
          "esperada expressão constante");
    }
    tabela.declarar(f(n, 1), n.classe(), t, !constante, constante ? valor : null, List.of(), null);
  }

  private boolean bloco(NoAst b) {
    tabela.abrir();
    boolean r = sequencia(b);
    tabela.fechar();
    return r;
  }

  private boolean sequencia(NoAst b) {
    boolean termina = false;
    // |= mantém a análise estática mesmo depois de um retorno.
    for (var c : b.filhos()) termina |= comando(c);
    return termina;
  }

  private boolean comando(NoAst n) {
    var a = n.filhos();
    NoAst x = a.isEmpty() ? null : a.get(0);
    switch (n.classe()) {
      case "Local", "Constante" -> declarar(n, false);
      case "IniciarSerial" -> {}
      case "Atribuicao" -> {
        var s = tabela.resolver(eh(x, "Nome") ? x : f(x, 0));
        exigir(s.mutavel(), x, "D-ESCRITA", "destino imutável: " + s.nome().texto());
        Tipo t = eh(x, "Nome") ? s.tipo() : expr(x, null).tipo();
        valores.put(x, new Valor(t, null));
        expr(fim(n), t);
      }
      case "Esperar" -> expr(x, T);
      case "EnviarByte" -> expr(x, U);
      case "Imprimir", "ImprimirLinha" -> {
        Tipo t = expr(x, null).tipo();
        exigir(
            t.numero() || Set.of(B, L, T, P).contains(t),
            x,
            "S-IMPRESSAO",
            "tipo não imprimível: " + t);
      }
      case "EscritaDigital", "EscritaPWM" -> {
        boolean pwm = eh(n, "EscritaPWM");
        expr(x, new Tipo(pwm ? "nen_caro" : "ceber_caro"));
        expr(fim(n), pwm ? U : L);
      }
      case "ChamadaComando" -> valores.put(x, chamada(x, true));
      case "Retorno" -> {
        exigir(retorno.equals(V) == a.isEmpty(), n, "F-RETORNO", "retorno esperado: " + retorno);
        if (x != null) expr(x, retorno);
        return true;
      }
      case "Se" -> {
        boolean presenca = eh(a.get(1), "Presenca");
        expr(x, presenca ? O : B);
        tabela.abrir();
        if (presenca) tabela.declarar(f(a.get(1), 0), "Presenca", U, false, null, List.of(), null);
        boolean positivo = sequencia(a.get(presenca ? 2 : 1));
        tabela.fechar();
        boolean negativo = eh(fim(n), "Senao") && bloco(f(fim(n), 0));
        return positivo && negativo;
      }
      case "Selecao" -> {
        Tipo t = expr(x, null).tipo();
        exigir(t.inteiro() || t.equals(B) || t.equals(L), x, "C-SELETOR", "seletor inválido");
        var vistos = new HashSet<Object>();
        boolean terminal = eh(fim(n), "Padrao");
        for (var ramo : a.subList(1, a.size())) {
          if (eh(ramo, "Caso")) {
            var v = expr(f(ramo, 0), t);
            exigir(v.fixo(), ramo, "C-CONST", "caso exige constante");
            exigir(vistos.add(v.dado()), ramo, "C-DUP", "caso duplicado: " + v.dado());
          }
          terminal &= bloco(fim(ramo));
        }
        return terminal;
      }
      case "Continuar", "Interromper" ->
          exigir(lacos > 0, n, "C-LACO", "comando fora de laço explícito");
      case "Para", "Enquanto", "FacaEnquanto", "Repetir" -> {
        lacos++;
        tabela.abrir();
        if (eh(n, "Para")) {
          for (var campo : a)
            switch (campo.classe()) {
              case "Condicao" -> expr(f(campo, 0), B);
              case "Bloco" -> bloco(campo);
              default -> comando(f(campo, 0));
            }
        } else if (eh(n, "FacaEnquanto")) {
          bloco(x);
          expr(fim(n), B);
        } else {
          if (eh(n, "Repetir")) {
            var v = inteiro(x);
            if (v.fixo()) exigir(v.z().signum() >= 0, x, "R-COUNT", "contagem negativa");
            else guardas.put(n, "R-COUNT");
          } else expr(x, B);
          bloco(fim(n));
        }
        tabela.fechar();
        lacos--;
      }
      default -> throw new IllegalStateException(n.classe());
    }
    return false;
  }

  private Valor inteiro(NoAst n) {
    var v = expr(n, null);
    exigir(v.tipo.inteiro(), n, "E-INTEIRO", "esperado inteiro");
    return v;
  }

  private Valor chamada(NoAst n, boolean comando) {
    var id = f(n, 0);
    var s = tabela.resolver(id);
    exigir(s.categoria().equals("Funcao"), id, "F-NOME", "nome não é função");
    exigir(!inicializando, n, "T-INICIO", "chamada durante inicialização de instantes");
    exigir(comando || !s.tipo().equals(V), n, "F-VAZIO", "procedimento não produz valor");
    if (rotina != null) chamadas.get(rotina).add(id);
    var args = n.filhos().size() > 1 ? fim(n).filhos() : List.<NoAst>of();
    exigir(
        args.size() == s.parametros().size(),
        id,
        "F-ARIDADE",
        "esperados " + s.parametros().size() + " argumentos, recebidos " + args.size());
    for (int i = 0; i < args.size(); i++) expr(args.get(i), s.parametros().get(i));
    return new Valor(s.tipo(), null);
  }

  private Valor acesso(NoAst n) {
    var s = tabela.resolver(f(n, 0));
    Tipo t = s.tipo();
    exigir(t.vetor() && !s.categoria().equals("Funcao"), n, "V-TIPO", "esperado vetor");
    var indice = inteiro(f(n, 1));
    Object valor = null;
    if (indice.fixo()) {
      exigir(
          indice.z().signum() >= 0 && indice.z().compareTo(valueOf(t.tamanho())) < 0,
          n,
          "V-INDEX",
          "índice fora de 0.." + (t.tamanho() - 1));
      if (s.valor() instanceof List<?> itens) valor = itens.get(indice.z().intValue());
    } else guardas.put(n, "V-INDEX");
    return new Valor(t.elemento(), valor);
  }

  private Valor lista(NoAst n, Tipo t) {
    exigir(t != null && t.vetor(), n, "V-TIPO", "lista exige destino vetorial");
    exigir(
        !n.filhos().isEmpty() && f(n, 0).filhos().size() == t.tamanho(),
        n,
        "V-TAM",
        "esperados " + t.tamanho() + " elementos");
    var itens = new ArrayList<Object>();
    for (var e : f(n, 0).filhos()) itens.add(expr(e, t.elemento()).dado());
    return new Valor(t, itens.contains(null) ? null : List.copyOf(itens));
  }

  private Valor expr(NoAst n, Tipo esperado) {
    Tipo padrao = esperado != null && esperado.inteiro() ? esperado : I;
    Valor v =
        switch (n.classe()) {
          case "Inteiro" -> faixa(n, padrao, numeral(n));
          case "Real" -> finito(n, Float.parseFloat(n.texto()));
          case "Texto" -> new Valor(P, n.texto());
          case "Logico" -> new Valor(B, texto(n).equals("maer"));
          case "Nivel" -> new Valor(L, texto(n));
          case "Nome" -> {
            var s = tabela.resolver(n);
            exigir(!s.categoria().equals("Funcao"), n, "F-NOME", "função exige chamada");
            exigir(
                !inicializando || !pendentes.contains(n.nomeCanonico()),
                n,
                "T-LEITURA",
                "instante ainda não inicializado");
            yield new Valor(s.tipo(), s.valor());
          }
          case "LerSerial" -> new Valor(O, null);
          case "Relogio" -> new Valor(H, null);
          case "LerDigital", "LerAnalogico" -> {
            var s = tabela.resolver(f(n, 0));
            boolean adc = eh(n, "LerAnalogico");
            exigir(
                adc
                    ? s.tipo().nome().equals("nen_cen")
                    : Set.of("ceber_cen", "ceber_calad").contains(s.tipo().nome()),
                n,
                "P-LEITURA",
                "entrada incompatível");
            yield new Valor(adc ? ADC : L, null);
          }
          case "Chamada" -> chamada(n, false);
          case "Acesso" -> acesso(n);
          case "Lista" -> lista(n, esperado);
          case "Duracao" -> {
            var den = numeral(fim(n));
            var num = numeral(f(n, 0)).multiply(valueOf(1000));
            exigir(
                den.signum() > 0 && num.mod(den).signum() == 0,
                n,
                "T-RANGE",
                "duração deve ter milissegundos inteiros e denominador positivo");
            yield faixa(n, T, num.divide(den));
          }
          case "Conversao" -> converter(n);
          case "Bits" -> bits(n);
          case "Unaria" -> unaria(n, padrao);
          case "Binaria" -> binaria(n, padrao);
          default -> throw new IllegalStateException(n.classe());
        };
    exigir(
        esperado == null || esperado.equals(v.tipo),
        n,
        "E-TIPO",
        "esperado " + esperado + ", encontrado " + v.tipo);
    valores.put(n, v);
    return v;
  }

  private Valor faixa(NoAst n, Tipo t, BigInteger z) {
    exigir(
        z.compareTo(t.minimo()) >= 0 && z.compareTo(t.maximo()) <= 0,
        n,
        t.equals(T) ? "T-RANGE" : "I-RANGE",
        "valor " + z + " fora da faixa de " + t);
    return new Valor(t, z);
  }

  private Valor finito(NoAst n, float x) {
    exigir(Float.isFinite(x), n, "F-RANGE", "resultado não finito");
    return new Valor(F, x);
  }

  private Valor dinamico(NoAst n, Tipo t, String codigo) {
    if (!codigo.isEmpty()) guardas.put(n, codigo);
    return new Valor(t, null);
  }

  private Valor converter(NoAst n) {
    Tipo t = tipo(n);
    var v = expr(fim(n), null);
    exigir(v.tipo.numero(), n, "E-CONVERSAO", "conversão exige número");
    if (t.equals(v.tipo)) return v;
    if (!v.fixo()) return dinamico(n, t, t.equals(F) ? "F-RANGE" : "I-RANGE");
    if (t.equals(F)) return finito(n, v.z().floatValue());
    return faixa(n, t, v.tipo.equals(F) ? new BigDecimal((double) v.real()).toBigInteger() : v.z());
  }

  private Valor bits(NoAst n) {
    Tipo t = tipo(n);
    String op = texto(n);
    var a = expr(f(n, 1), t);
    if (op.equals("û_min")) return new Valor(t, a.fixo() ? a.z().xor(t.maximo()) : null);
    boolean shift = op.equals("dûn_min") || op.equals("rhûn_min");
    var b = shift ? inteiro(fim(n)) : expr(fim(n), t);
    if (shift && b.fixo())
      exigir(
          b.z().signum() >= 0 && b.z().compareTo(valueOf(t.largura())) < 0,
          n,
          "B-SHIFT",
          "contagem fora da largura");
    if (!a.fixo() || !b.fixo())
      return dinamico(n, t, shift ? (op.equals("dûn_min") ? "B-SHIFT I-RANGE" : "B-SHIFT") : "");
    return faixa(
        n,
        t,
        switch (op) {
          case "a_min" -> a.z().and(b.z());
          case "egor_min" -> a.z().or(b.z());
          case "egor_pen" -> a.z().xor(b.z());
          case "dûn_min" -> a.z().shiftLeft(b.z().intValue());
          default -> a.z().shiftRight(b.z().intValue());
        });
  }

  private Valor unaria(NoAst n, Tipo padrao) {
    NoAst x = f(n, 0);
    if (texto(n).equals("û")) {
      var v = expr(x, B);
      return new Valor(B, v.fixo() ? !(boolean) v.dado : null);
    }
    if (eh(x, "Inteiro")) {
      var z = numeral(x);
      valores.put(x, new Valor(padrao, z));
      return faixa(n, padrao, z.negate());
    }
    var v = expr(x, pista(x) == null ? padrao : null);
    exigir(v.tipo.numero(), n, "E-OPERADOR", "negação exige número");
    if (!v.fixo()) return dinamico(n, v.tipo, v.tipo.inteiro() ? "I-RANGE" : "");
    return v.tipo.inteiro() ? faixa(n, v.tipo, v.z().negate()) : finito(n, -v.real());
  }

  // Descobre o operando que fixa a largura sem avaliar chamadas nem leituras.
  private Tipo pista(NoAst n) {
    return switch (n.classe()) {
      case "Inteiro" -> null;
      case "Nome" -> tabela.resolver(n).tipo();
      case "Acesso" -> tabela.resolver(f(n, 0)).tipo().elemento();
      case "Chamada" -> tabela.resolver(f(n, 0)).tipo();
      case "LerAnalogico" -> ADC;
      case "Conversao", "Bits" -> tipo(n);
      case "Unaria" -> texto(n).equals("-") ? pista(f(n, 0)) : B;
      case "Binaria" -> {
        if (!Set.of("+", "-", "*", "/", "%").contains(texto(n))) yield B;
        Tipo a = pista(f(n, 0));
        yield a != null ? a : pista(fim(n));
      }
      default -> V;
    };
  }

  private Valor binaria(NoAst n, Tipo padrao) {
    String op = texto(n);
    NoAst esq = f(n, 0), dir = fim(n);
    if (op.equals("a") || op.equals("egor")) {
      var a = expr(esq, B);
      var b = expr(dir, B);
      if (!a.fixo() || !b.fixo()) return new Valor(B, null);
      return new Valor(
          B,
          op.equals("a")
              ? (boolean) a.dado && (boolean) b.dado
              : (boolean) a.dado || (boolean) b.dado);
    }
    boolean rel = Set.of("==", "!=", "<", ">", "<=", ">=").contains(op);
    Tipo dica = pista(esq);
    if (dica == null) dica = pista(dir);
    Tipo contexto = dica == null ? (rel ? I : padrao) : dica.inteiro() ? dica : null;
    var a = expr(esq, contexto);
    var b = expr(dir, a.tipo);
    Tipo t = a.tipo;
    boolean fixos = a.fixo() && b.fixo();
    if (rel) {
      exigir(
          t.numero()
              || t.equals(T)
              || ((op.equals("==") || op.equals("!=")) && (t.equals(B) || t.equals(L))),
          n,
          "E-COMPARACAO",
          "comparação inválida para " + t);
      if (!fixos) return new Valor(B, null);
      int c =
          t.equals(F)
              ? (a.real() == b.real() ? 0 : Float.compare(a.real(), b.real()))
              : t.equals(B) || t.equals(L)
                  ? (a.dado.equals(b.dado) ? 0 : 1)
                  : a.z().compareTo(b.z());
      return new Valor(
          B,
          switch (op) {
            case "==" -> c == 0;
            case "!=" -> c != 0;
            case "<" -> c < 0;
            case ">" -> c > 0;
            case "<=" -> c <= 0;
            default -> c >= 0;
          });
    }
    if (t.equals(H) && op.equals("-")) return new Valor(T, null);
    exigir(
        t.numero() || t.equals(T) && (op.equals("+") || op.equals("-")),
        n,
        "E-OPERADOR",
        "operação inválida para " + t);
    if (t.equals(F)) {
      exigir(!op.equals("%"), n, "E-OPERADOR", "resto exige inteiros");
      boolean div = op.equals("/");
      exigir(!div || !b.fixo() || b.real() != 0, n, "F-ZERO", "divisão real por zero");
      if (!fixos) return dinamico(n, F, div ? "F-ZERO F-RANGE" : "F-RANGE");
      return finito(
          n,
          switch (op) {
            case "+" -> a.real() + b.real();
            case "-" -> a.real() - b.real();
            case "*" -> a.real() * b.real();
            default -> a.real() / b.real();
          });
    }
    boolean div = op.equals("/") || op.equals("%");
    exigir(!div || !b.fixo() || b.z().signum() != 0, n, "I-ZERO", "divisor inteiro zero");
    if (!fixos) return dinamico(n, t, t.equals(T) ? "T-RANGE" : div ? "I-ZERO I-RANGE" : "I-RANGE");
    exigir(
        !div || !t.sinal() || !a.z().equals(t.minimo()) || !b.z().equals(ONE.negate()),
        n,
        "I-RANGE",
        "mínimo com sinal e divisor -1");
    return faixa(
        n,
        t,
        switch (op) {
          case "+" -> a.z().add(b.z());
          case "-" -> a.z().subtract(b.z());
          case "*" -> a.z().multiply(b.z());
          case "/" -> a.z().divide(b.z());
          default -> a.z().remainder(b.z());
        });
  }
}
