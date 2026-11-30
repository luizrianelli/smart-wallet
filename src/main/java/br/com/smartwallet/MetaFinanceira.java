package br.com.smartwallet;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity @Table(name="metas_financeiras")
public class MetaFinanceira {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @Column(nullable=false) public Long usuarioId;
    @Column(nullable=false, length=100) public String titulo;
    @Column(nullable=false, precision=15, scale=2) public BigDecimal valorAlvo;
    @Column(nullable=false, precision=15, scale=2) public BigDecimal valorAtual;
    @Column(nullable=false) public LocalDate prazo;
}
