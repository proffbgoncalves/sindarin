package sindarin;

import java.math.BigInteger;
import java.util.Set;

/** O tamanho zero distingue escalares de vetores. */
record Tipo(String nome, int largura, int tamanho) {
  static final Tipo I = new Tipo("nedia", 32, 0),
      U = new Tipo("nedia_min", 8, 0),
      ADC = new Tipo("nedia_min", 16, 0),
      F = new Tipo("nen"),
      B = new Tipo("maer_peth"),
      L = new Tipo("calad_gwath"),
      T = new Tipo("aur"),
      H = new Tipo("aur<hí>"),
      P = new Tipo("peth"),
      O = new Tipo("cen_min"),
      V = new Tipo("pen");

  Tipo(String nome) {
    this(nome, 0, 0);
  }

  boolean vetor() {
    return tamanho > 0;
  }

  Tipo elemento() {
    return new Tipo(nome, largura, 0);
  }

  boolean inteiro() {
    return !vetor() && largura > 0;
  }

  boolean numero() {
    return inteiro() || equals(F);
  }

  boolean recurso() {
    return Set.of("ceber_caro", "ceber_cen", "ceber_calad", "nen_cen", "nen_caro").contains(nome);
  }

  boolean sinal() {
    return nome.equals("nedia");
  }

  BigInteger minimo() {
    return sinal() ? BigInteger.ONE.shiftLeft(largura - 1).negate() : BigInteger.ZERO;
  }

  BigInteger maximo() {
    return BigInteger.ONE
        .shiftLeft(equals(T) ? 32 : largura - (sinal() ? 1 : 0))
        .subtract(BigInteger.ONE);
  }

  public String toString() {
    return vetor()
        ? "[" + elemento() + "; " + tamanho + "]"
        : nome + (inteiro() ? "<" + largura + ">" : "");
  }
}
