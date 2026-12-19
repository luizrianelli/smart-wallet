package br.com.smartwallet;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Base comum de despesas ({@link Transacao}) e receitas ({@link Receita}): um valor com data,
 * descrição e categoria, que pertence a um usuário. Quando lançado em outra moeda, guarda também
 * o valor digitado e a cotação usada na conversão.
 */
@MappedSuperclass
public abstract class Lancamento {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    @Column(nullable=false)
    private Long usuarioId;
    @Column(nullable=false, precision=15, scale=2)
    private BigDecimal valor;
    @Column(nullable=false)
    private LocalDate data;
    @Column(nullable=false, length=250)
    private String descricao;
    @Column(nullable=false, length=60)
    private String categoria;
    @Column(length=3)
    private String moedaOriginal;
    @Column(precision=15, scale=2)
    private BigDecimal valorOriginal;
    @Column(precision=19, scale=8)
    private BigDecimal cotacao;

    /** Exigido pelo JPA. */
    protected Lancamento() {}

    protected Lancamento(Long usuarioId) {
        this.usuarioId=Objects.requireNonNull(usuarioId);
    }

    /** Atualiza o lançamento com valores já convertidos para a moeda da conta. */
    public void atualizar(CambioService.Valores valores,LocalDate data,String descricao,String categoria) {
        this.valor=Objects.requireNonNull(valores.valor());
        this.moedaOriginal=valores.moedaOriginal();
        this.valorOriginal=valores.valorOriginal();
        this.cotacao=valores.cotacao();
        this.data=Objects.requireNonNull(data);
        this.descricao=descricao.trim();
        this.categoria=categoria.trim();
    }

    /** Atualiza com um valor que já está na moeda da conta. */
    public void atualizar(BigDecimal valor,LocalDate data,String descricao,String categoria) {
        atualizar(new CambioService.Valores(valor,null,null,null),data,descricao,categoria);
    }

    public Long getId() { return id; }
    public Long getUsuarioId() { return usuarioId; }
    public BigDecimal getValor() { return valor; }
    public LocalDate getData() { return data; }
    public String getDescricao() { return descricao; }
    public String getCategoria() { return categoria; }
    public String getMoedaOriginal() { return moedaOriginal; }
    public BigDecimal getValorOriginal() { return valorOriginal; }
    public BigDecimal getCotacao() { return cotacao; }
}
