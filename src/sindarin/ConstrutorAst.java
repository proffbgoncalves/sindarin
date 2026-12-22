package sindarin;

import java.util.ArrayList;
import java.util.List;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.TerminalNode;
import sindarin.gen.SindarinParser.*;
import sindarin.gen.SindarinParserBaseVisitor;

/** Reduz a árvore concreta somente depois de uma análise sem erros. */
public final class ConstrutorAst extends SindarinParserBaseVisitor<NoAst> {
    private final Posicoes pos;

    private ConstrutorAst(Posicoes pos) { this.pos = pos; }

    public static NoAst construir(Analisador.ResultadoCompleto resultado) {
        if (!resultado.ok()) throw new IllegalArgumentException("Fonte inválida");
        return new ConstrutorAst(resultado.lexico().posicoes()).visit(resultado.arvore());
    }

    private NoAst no(String classe, Token t, String texto, List<NoAst> filhos) {
        int i = t.getStartIndex();
        return new NoAst(classe, texto, pos.linha(i), pos.coluna(i), filhos);
    }

    private NoAst folha(String classe, TerminalNode t) {
        return no(classe, t.getSymbol(), t.getText(), List.of());
    }

    // A ordem dos filhos segue o arquivo. Pontuação e marcadores não geram nós.
    private NoAst grupo(String classe, ParserRuleContext c) {
        var filhos = new ArrayList<NoAst>();
        for (var filho : c.children) {
            if (filho instanceof ParserRuleContext regra) filhos.add(visit(regra));
            else if (filho instanceof TerminalNode terminal) {
                switch (terminal.getSymbol().getType()) {
                    case sindarin.gen.SindarinParser.ID -> filhos.add(folha("Nome", terminal));
                    case sindarin.gen.SindarinParser.INT_LITERAL -> filhos.add(folha("Inteiro", terminal));
                }
            }
        }
        return no(classe, c.start, "", filhos);
    }

    // Cada operador reduz o acumulador à esquerda com o próximo operando.
    private NoAst binaria(ParserRuleContext c) {
        NoAst atual = visit(c.getChild(0));
        for (int i = 1; i < c.getChildCount(); i += 2) {
            var op = c.getChild(i);
            Token token = op instanceof TerminalNode t ? t.getSymbol() : ((ParserRuleContext) op).start;
            atual = no("Binaria", token, op.getText(), List.of(atual, visit(c.getChild(i+1))));
        }
        return atual;
    }

    @Override public NoAst visitExpressaoUnaria(ExpressaoUnariaContext c) {
        if (c.primario() != null) return visit(c.primario());
        return no("Unaria", c.start, c.start.getText(), List.of(visit(c.expressaoUnaria())));
    }

    @Override public NoAst visitAtribuicao(AtribuicaoContext c) {
        NoAst alvo = folha("Nome", c.ID());
        if (c.indiceVetor() != null)
            alvo = no("Acesso", c.start, "", List.of(alvo, visit(c.indiceVetor().expressao())));
        return no("Atribuicao", c.ASSIGN().getSymbol(), "", List.of(alvo, visit(c.expressao())));
    }

    // Campos opcionais continuam distinguíveis quando só um deles está presente.
    @Override public NoAst visitLacoPara(LacoParaContext c) {
        var campos = new ArrayList<NoAst>();
        if (c.inicio != null) campos.add(campo("Inicio", c.inicio));
        if (c.condicao != null) campos.add(campo("Condicao", c.condicao));
        if (c.passo != null) campos.add(campo("Passo", c.passo));
        campos.add(visit(c.bloco()));
        return no("Para", c.start, "", campos);
    }

    private NoAst campo(String nome, ParserRuleContext c) {
        return no(nome, c.start, "", List.of(visit(c)));
    }

    @Override public NoAst visitAcaoEscreverPlaca(AcaoEscreverPlacaContext c) {
        String classe = c.DIGITAL_WRITE() != null ? "EscritaDigital" : "EscritaPWM";
        return grupo(classe, c);
    }

    @Override public NoAst visitLiteral(LiteralContext c) {
        String tipo = switch (c.start.getType()) {
            case sindarin.gen.SindarinParser.INT_LITERAL -> "Inteiro";
            case sindarin.gen.SindarinParser.FLOAT_LITERAL -> "Real";
            case sindarin.gen.SindarinParser.STRING_LITERAL -> "Texto";
            case sindarin.gen.SindarinParser.TRUE, sindarin.gen.SindarinParser.FALSE -> "Logico";
            default -> "Nivel";
        };
        return no(tipo, c.start, c.getText(), List.of());
    }

    @Override public NoAst visitPrograma(ProgramaContext c) {
        return grupo("Programa", c);
    }

    @Override public NoAst visitBlocoRecursos(BlocoRecursosContext c) {
        return grupo("Recursos", c);
    }

    @Override public NoAst visitBlocoSetup(BlocoSetupContext c) {
        return grupo("Inicializacao", c);
    }

    @Override public NoAst visitBlocoLoop(BlocoLoopContext c) {
        return grupo("Ciclo", c);
    }

    @Override public NoAst visitDeclaracaoRecurso(DeclaracaoRecursoContext c) {
        return grupo("Recurso", c);
    }

    @Override public NoAst visitDeclaracaoConstante(DeclaracaoConstanteContext c) {
        return grupo("Constante", c);
    }

    @Override public NoAst visitDeclaracaoVariavelGlobal(DeclaracaoVariavelGlobalContext c) {
        return grupo("Global", c);
    }

    @Override public NoAst visitDeclaracaoVariavelLocal(DeclaracaoVariavelLocalContext c) {
        return grupo("Local", c);
    }

    @Override public NoAst visitTipoVetor(TipoVetorContext c) {
        return grupo("TipoVetor", c);
    }

    @Override public NoAst visitDeclaracaoFuncao(DeclaracaoFuncaoContext c) {
        return grupo("Funcao", c);
    }

    @Override public NoAst visitParametros(ParametrosContext c) {
        return grupo("Parametros", c);
    }

    @Override public NoAst visitParametro(ParametroContext c) {
        return grupo("Parametro", c);
    }

    @Override public NoAst visitBloco(BlocoContext c) {
        return grupo("Bloco", c);
    }

    @Override public NoAst visitComandoInterromper(ComandoInterromperContext c) {
        return grupo("Interromper", c);
    }

    @Override public NoAst visitComandoContinuar(ComandoContinuarContext c) {
        return grupo("Continuar", c);
    }

    @Override public NoAst visitComandoRetorno(ComandoRetornoContext c) {
        return grupo("Retorno", c);
    }

    @Override public NoAst visitInicializacaoSerial(InicializacaoSerialContext c) {
        return grupo("IniciarSerial", c);
    }

    @Override public NoAst visitAcaoImprimir(AcaoImprimirContext c) {
        return grupo("Imprimir", c);
    }

    @Override public NoAst visitAcaoImprimirLinha(AcaoImprimirLinhaContext c) {
        return grupo("ImprimirLinha", c);
    }

    @Override public NoAst visitAcaoEnviarByte(AcaoEnviarByteContext c) {
        return grupo("EnviarByte", c);
    }

    @Override public NoAst visitAcaoEsperar(AcaoEsperarContext c) {
        return grupo("Esperar", c);
    }

    @Override public NoAst visitAcaoChamar(AcaoChamarContext c) {
        return grupo("ChamadaComando", c);
    }

    @Override public NoAst visitChamadaAcao(ChamadaAcaoContext c) {
        return grupo("ChamadaComando", c);
    }

    @Override public NoAst visitCondicional(CondicionalContext c) {
        return grupo("Se", c);
    }

    @Override public NoAst visitVinculoPresenca(VinculoPresencaContext c) {
        return grupo("Presenca", c);
    }

    @Override public NoAst visitSenao(SenaoContext c) {
        return grupo("Senao", c);
    }

    @Override public NoAst visitSelecao(SelecaoContext c) {
        return grupo("Selecao", c);
    }

    @Override public NoAst visitCasoSelecao(CasoSelecaoContext c) {
        return grupo("Caso", c);
    }

    @Override public NoAst visitCasoPadrao(CasoPadraoContext c) {
        return grupo("Padrao", c);
    }

    @Override public NoAst visitLacoEnquanto(LacoEnquantoContext c) {
        return grupo("Enquanto", c);
    }

    @Override public NoAst visitRepeticaoContada(RepeticaoContadaContext c) {
        return grupo("Repetir", c);
    }

    @Override public NoAst visitLacoFacaEnquanto(LacoFacaEnquantoContext c) {
        return grupo("FacaEnquanto", c);
    }

    @Override public NoAst visitInicializacaoDeclaracao(InicializacaoDeclaracaoContext c) {
        return grupo("Local", c);
    }

    @Override public NoAst visitPrimarioAcessoVetor(PrimarioAcessoVetorContext c) {
        return grupo("Acesso", c);
    }

    @Override public NoAst visitPrimarioLeituraSerial(PrimarioLeituraSerialContext c) {
        return grupo("LerSerial", c);
    }

    @Override public NoAst visitPrimarioRelogio(PrimarioRelogioContext c) {
        return grupo("Relogio", c);
    }

    @Override public NoAst visitPrimarioLeituraDigital(PrimarioLeituraDigitalContext c) {
        return grupo("LerDigital", c);
    }

    @Override public NoAst visitPrimarioLeituraAnalogica(PrimarioLeituraAnalogicaContext c) {
        return grupo("LerAnalogico", c);
    }

    @Override public NoAst visitChamada(ChamadaContext c) {
        return grupo("Chamada", c);
    }

    @Override public NoAst visitArgumentos(ArgumentosContext c) {
        return grupo("Argumentos", c);
    }

    @Override public NoAst visitListaVetorial(ListaVetorialContext c) {
        return grupo("Lista", c);
    }

    @Override public NoAst visitConstrutorDuracao(ConstrutorDuracaoContext c) {
        return grupo("Duracao", c);
    }

    @Override public NoAst visitTipoRecurso(TipoRecursoContext c) {
        return no("Capacidade", c.start, c.start.getText(), grupo("Capacidade", c).filhos());
    }

    @Override public NoAst visitTipoEscalar(TipoEscalarContext c) {
        return no("Tipo", c.start, c.start.getText(), grupo("Tipo", c).filhos());
    }

    @Override public NoAst visitLarguraInteira(LarguraInteiraContext c) {
        return folha("Largura", c.INT_LITERAL());
    }

    @Override public NoAst visitQualificadorInstante(QualificadorInstanteContext c) {
        return folha("Instante", c.MILLIS());
    }

    @Override public NoAst visitConstrutorPino(ConstrutorPinoContext c) {
        return no("Pino", c.start, c.start.getText(), grupo("Pino", c).filhos());
    }

    @Override public NoAst visitConversao(ConversaoContext c) {
        return no("Conversao", c.start, c.start.getText(), grupo("Conversao", c).filhos());
    }

    @Override public NoAst visitOperacaoBits(OperacaoBitsContext c) {
        return no("Bits", c.start, c.start.getText(), grupo("Bits", c).filhos());
    }

    @Override public NoAst visitPrimarioIdentificador(PrimarioIdentificadorContext c) {
        return folha("Nome", c.ID());
    }

    @Override public NoAst visitExpressaoOu(ExpressaoOuContext c) {
        return binaria(c);
    }

    @Override public NoAst visitExpressaoE(ExpressaoEContext c) {
        return binaria(c);
    }

    @Override public NoAst visitExpressaoRelacional(ExpressaoRelacionalContext c) {
        return binaria(c);
    }

    @Override public NoAst visitExpressaoAditiva(ExpressaoAditivaContext c) {
        return binaria(c);
    }

    @Override public NoAst visitExpressaoMultiplicativa(ExpressaoMultiplicativaContext c) {
        return binaria(c);
    }

    // Regras de passagem, incluindo parênteses, têm um só filho não terminal.
    // Falhar explicitamente caso a gramática ganhe uma construção sem tratamento.
    @Override public NoAst visitChildren(org.antlr.v4.runtime.tree.RuleNode n) {
        ParserRuleContext unico = null;
        for (int i = 0; i < n.getChildCount(); i++) {
            if (n.getChild(i) instanceof ParserRuleContext regra) {
                if (unico != null) throw new IllegalStateException(n.getClass().getSimpleName());
                unico = regra;
            }
        }
        if (unico == null) throw new IllegalStateException(n.getClass().getSimpleName());
        return visit(unico);
    }
}
