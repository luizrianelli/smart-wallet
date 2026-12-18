package br.com.smartwallet;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity @Table(name="transacoes")
public class Transacao {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @Column(nullable=false) public Long usuarioId;
    @Column(nullable=false, precision=15, scale=2) public BigDecimal valor;
    @Column(nullable=false) public LocalDate data;
    @Column(nullable=false, length=250) public String descricao;
    @Column(nullable=false, length=60) public String categoria;
    /** Quando lançado em outra moeda: moeda e valor digitados e a cotação usada na conversão. */
    @Column(length=3) public String moedaOriginal;
    @Column(precision=15, scale=2) public BigDecimal valorOriginal;
    @Column(precision=19, scale=8) public BigDecimal cotacao;
}
