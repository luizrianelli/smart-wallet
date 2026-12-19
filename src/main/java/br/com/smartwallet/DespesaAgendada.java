package br.com.smartwallet;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Optional;

/**
 * Conta que se repete no calendário: conta única, mensalidade ou compra parcelada
 * (ou uma receita mensal, conforme a natureza). Ela só vira despesa ou receita de verdade
 * quando a pessoa confirma o pagamento de uma ocorrência.
 */
@Entity @Table(name="despesas_agendadas")
public class DespesaAgendada {
    public enum Tipo { UNICA, MENSAL, PARCELADA }
    public enum Natureza { DESPESA, RECEITA }

    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    @Column(nullable=false)
    private Long usuarioId;
    @Column(nullable=false, length=250)
    private String descricao;
    @Column(nullable=false, length=60)
    private String categoria;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=20)
    private Tipo tipo;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=20)
    private Natureza natureza=Natureza.DESPESA;
    @Column(nullable=false, precision=15, scale=2)
    private BigDecimal valor;
    @Column(nullable=false, precision=15, scale=2)
    private BigDecimal juros;
    @Column(nullable=false)
    private LocalDate primeiroVencimento;
    @Column(nullable=false)
    private int parcelas;
    private LocalDate encerradaEm;

    protected DespesaAgendada() {}

    public DespesaAgendada(Long usuarioId,String descricao,String categoria,Tipo tipo,Natureza natureza,
            BigDecimal valor,BigDecimal juros,LocalDate primeiroVencimento,int parcelas) {
        this.usuarioId=Objects.requireNonNull(usuarioId);
        this.descricao=descricao.trim();
        this.categoria=categoria.trim();
        this.tipo=Objects.requireNonNull(tipo);
        this.natureza=Objects.requireNonNull(natureza);
        this.valor=Objects.requireNonNull(valor);
        this.juros=Objects.requireNonNull(juros);
        this.primeiroVencimento=Objects.requireNonNull(primeiroVencimento);
        this.parcelas=parcelas;
    }

    /** Número da ocorrência (0 = primeira) que cai no mês, se houver. Mensalidades não terminam. */
    public Optional<Integer> ocorrenciaNoMes(YearMonth mes) {
        long n=ChronoUnit.MONTHS.between(YearMonth.from(primeiroVencimento),mes);
        if(n<0 || (tipo!=Tipo.MENSAL && n>=parcelas)) return Optional.empty();
        return Optional.of((int)n);
    }

    /** Vencimento da ocorrência n: mesmo dia do primeiro, ou o último dia do mês quando ele não existe. */
    public LocalDate vencimento(int n) { return primeiroVencimento.plusMonths(n); }

    /** Valor da ocorrência n. No parcelamento, os centavos que sobram da divisão vão para a última parcela. */
    public BigDecimal valorDaOcorrencia(int n) {
        BigDecimal total=valor.add(juros);
        if(tipo!=Tipo.PARCELADA) return total;
        BigDecimal base=total.divide(BigDecimal.valueOf(parcelas),2,RoundingMode.DOWN);
        return n==parcelas-1 ? total.subtract(base.multiply(BigDecimal.valueOf(parcelas-1))) : base;
    }

    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isReceita() { return natureza==Natureza.RECEITA; }

    public boolean encerrada() { return encerradaEm!=null; }

    /** Diz se a ocorrência com esse vencimento foi cancelada pelo encerramento da série. */
    public boolean canceladaEm(LocalDate vencimento) { return encerradaEm!=null && !vencimento.isBefore(encerradaEm); }

    /** Encerra a série a partir dessa data (mantém a data mais antiga se já estava encerrada). */
    public void encerrar(LocalDate desde) {
        if(encerradaEm==null || desde.isBefore(encerradaEm)) encerradaEm=desde;
    }

    /** Cria o lançamento real (despesa ou receita) de uma ocorrência paga. */
    public Lancamento lancar(BigDecimal valorPago,LocalDate pagaEm) {
        Lancamento l=isReceita() ? new Receita(usuarioId) : new Transacao(usuarioId);
        l.atualizar(valorPago,pagaEm,descricao,categoria);
        return l;
    }

    public Long getId() { return id; }
    public Long getUsuarioId() { return usuarioId; }
    public String getDescricao() { return descricao; }
    public String getCategoria() { return categoria; }
    public Tipo getTipo() { return tipo; }
    public Natureza getNatureza() { return natureza; }
    public BigDecimal getValor() { return valor; }
    public BigDecimal getJuros() { return juros; }
    public LocalDate getPrimeiroVencimento() { return primeiroVencimento; }
    public int getParcelas() { return parcelas; }
    public LocalDate getEncerradaEm() { return encerradaEm; }
}

/** Confirmação de que uma ocorrência foi paga (ou recebida), ligada ao lançamento que ela gerou. */
@Entity @Table(name="pagamentos_agendados")
class PagamentoAgendado {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    @Column(nullable=false)
    private Long agendaId;
    @Column(nullable=false)
    private LocalDate vencimento;
    @Column(unique=true)
    private Long transacaoId;
    @Column(unique=true)
    private Long receitaId;

    protected PagamentoAgendado() {}

    PagamentoAgendado(Long agendaId,LocalDate vencimento,Lancamento lancamento) {
        this.agendaId=agendaId;
        this.vencimento=vencimento;
        if(lancamento instanceof Receita) receitaId=lancamento.getId();
        else transacaoId=lancamento.getId();
    }

    Long getId() { return id; }
    Long getAgendaId() { return agendaId; }
    LocalDate getVencimento() { return vencimento; }
    Long getTransacaoId() { return transacaoId; }
    Long getReceitaId() { return receitaId; }
}
