package br.com.smartwallet;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity @Table(name="despesas_agendadas")
public class DespesaAgendada {
    public enum Tipo { UNICA, MENSAL, PARCELADA }
    public enum Natureza { DESPESA, RECEITA }
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @Column(nullable=false) public Long usuarioId;
    @Column(nullable=false,length=250) public String descricao;
    @Column(nullable=false,length=60) public String categoria;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) public Tipo tipo;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) public Natureza natureza=Natureza.DESPESA;
    @Column(nullable=false,precision=15,scale=2) public BigDecimal valor;
    @Column(nullable=false,precision=15,scale=2) public BigDecimal juros;
    @Column(nullable=false) public LocalDate primeiroVencimento;
    @Column(nullable=false) public int parcelas;
    public LocalDate encerradaEm;
}

@Entity @Table(name="pagamentos_agendados")
class PagamentoAgendado {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @Column(nullable=false) public Long agendaId;
    @Column(nullable=false) public LocalDate vencimento;
    @Column(unique=true) public Long transacaoId;
    @Column(unique=true) public Long receitaId;
}
