package sindarin;

import java.util.List;

/** Nó independente do ANTLR. Texto preserva o lexema original quando houver. */
public record NoAst(String classe, String texto, int linha, int coluna, List<NoAst> filhos) {
    public NoAst {
        filhos = List.copyOf(filhos);
    }

    public String nomeCanonico() {
        if (!classe.equals("Nome")) throw new IllegalStateException("Esperado um nome");
        return SindarinLexerNfc.nfc(texto);
    }

    public String exibir() {
        var saida = new StringBuilder();
        imprimir(saida, 0);
        return saida.toString();
    }

    private void imprimir(StringBuilder saida, int nivel) {
        saida.append("  ".repeat(nivel)).append(classe);
        if (!texto.isEmpty()) saida.append(' ').append(Main.mostrar(texto));
        saida.append(" @").append(linha).append(':').append(coluna).append('\n');
        for (NoAst filho : filhos) filho.imprimir(saida, nivel + 1);
    }
}
