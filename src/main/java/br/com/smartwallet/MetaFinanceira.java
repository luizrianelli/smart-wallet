package br.com.smartwallet;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Um objetivo financeiro com valor-alvo, quanto já foi guardado e prazo. */
@Entity @Table(name="metas_financeiras")
public class MetaFinanceira {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    @Column(nullable=false)
    private Long usuarioId;
    @Column(nullable=false, length=100)
    private String titulo;
    @Column(nullable=false, precision=15, scale=2)
    private BigDecimal valorAlvo;
    @Column(nullable=false, precision=15, scale=2)
    private BigDecimal valorAtual;
    @Column(nullable=false)
    private LocalDate prazo;

    protected MetaFinanceira() {}

    public MetaFinanceira(Long usuarioId) {
        this.usuarioId=Objects.requireNonNull(usuarioId);
    }

    public void atualizar(String titulo,BigDecimal valorAlvo,BigDecimal valorAtual,LocalDate prazo) {
        this.titulo=titulo.trim();
        this.valorAlvo=Objects.requireNonNull(valorAlvo);
        this.valorAtual=Objects.requireNonNull(valorAtual);
        this.prazo=Objects.requireNonNull(prazo);
    }

    public Long getId() { return id; }
    public Long getUsuarioId() { return usuarioId; }
    public String getTitulo() { return titulo; }
    public BigDecimal getValorAlvo() { return valorAlvo; }
    public BigDecimal getValorAtual() { return valorAtual; }
    public LocalDate getPrazo() { return prazo; }
}
