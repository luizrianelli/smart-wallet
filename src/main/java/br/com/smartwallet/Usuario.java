package br.com.smartwallet;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity @Table(name="usuarios")
public class Usuario {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @Column(nullable=false, length=100) public String nome;
    @Column(nullable=false, unique=true, length=254) public String email;
    @Column(nullable=false, length=100) public String senhaHash;
    @Column(nullable=false, precision=15, scale=2) public BigDecimal saldoInicial=BigDecimal.ZERO;
    /** Muda a cada troca de senha ou "sair de todos os aparelhos": invalida os tokens emitidos antes. */
    @Column(nullable=false) public int tokenVersao;
    /** Moeda em que a pessoa registra e vê os valores: BRL, EUR ou USD. */
    @Column(nullable=false,length=3) public String moeda="BRL";
    /** Conversa do Telegram ligada a esta conta (bot do Smart Wallet). */
    @com.fasterxml.jackson.annotation.JsonIgnore public Long telegramChatId;
    /** Código de uso único para ligar o Telegram, válido por poucos minutos. */
    @com.fasterxml.jackson.annotation.JsonIgnore @Column(length=16) public String telegramCodigo;
    @com.fasterxml.jackson.annotation.JsonIgnore public java.time.Instant telegramCodigoExpira;
}
