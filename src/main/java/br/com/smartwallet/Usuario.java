package br.com.smartwallet;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/** Dono de uma carteira. Guarda só o hash da senha, nunca a senha. */
@Entity @Table(name="usuarios")
public class Usuario {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    @Column(nullable=false, length=100)
    private String nome;
    @Column(nullable=false, unique=true, length=254)
    private String email;
    @JsonIgnore @Column(nullable=false, length=100)
    private String senhaHash;
    @Column(nullable=false, precision=15, scale=2)
    private BigDecimal saldoInicial=BigDecimal.ZERO;
    /** Muda a cada troca de senha ou "sair de todos os aparelhos": invalida os tokens emitidos antes. */
    @JsonIgnore @Column(nullable=false)
    private int tokenVersao;
    /** Moeda em que a pessoa registra e vê os valores: BRL, EUR ou USD. */
    @Column(nullable=false, length=3)
    private String moeda="BRL";
    /** Conversa do Telegram ligada a esta conta. */
    @JsonIgnore
    private Long telegramChatId;
    /** Código de uso único para ligar o Telegram, válido por poucos minutos. */
    @JsonIgnore @Column(length=16)
    private String telegramCodigo;
    @JsonIgnore
    private Instant telegramCodigoExpira;

    protected Usuario() {}

    public Usuario(String nome,String email,String senhaHash) {
        this.nome=nome.trim();
        this.email=Objects.requireNonNull(email);
        this.senhaHash=Objects.requireNonNull(senhaHash);
    }

    /** Troca a senha e derruba todas as sessões abertas com a senha antiga. */
    public void trocarSenha(String novoHash) {
        this.senhaHash=Objects.requireNonNull(novoHash);
        encerrarSessoes();
    }

    /** Invalida todos os tokens já emitidos para esta conta. */
    public void encerrarSessoes() { tokenVersao++; }

    /** Diz se um token emitido com esta versão ainda vale. */
    public boolean sessaoValida(int versaoDoToken) { return tokenVersao==versaoDoToken; }

    public void definirSaldoInicial(BigDecimal valor) { this.saldoInicial=Objects.requireNonNull(valor); }

    public void alterarMoeda(String moeda) { this.moeda=Objects.requireNonNull(moeda); }

    public void gerarCodigoTelegram(String codigo,Instant expiraEm) {
        this.telegramCodigo=codigo;
        this.telegramCodigoExpira=expiraEm;
    }

    public boolean codigoTelegramValido(Instant agora) {
        return telegramCodigo!=null && telegramCodigoExpira!=null && !telegramCodigoExpira.isBefore(agora);
    }

    public void conectarTelegram(Long chatId) {
        this.telegramChatId=Objects.requireNonNull(chatId);
        gerarCodigoTelegram(null,null);
    }

    public void desconectarTelegram() {
        this.telegramChatId=null;
        gerarCodigoTelegram(null,null);
    }

    public boolean telegramConectado() { return telegramChatId!=null; }

    public Long getId() { return id; }
    public String getNome() { return nome; }
    public String getEmail() { return email; }
    @JsonIgnore public String getSenhaHash() { return senhaHash; }
    public BigDecimal getSaldoInicial() { return saldoInicial; }
    @JsonIgnore public int getTokenVersao() { return tokenVersao; }
    public String getMoeda() { return moeda; }
    @JsonIgnore public Long getTelegramChatId() { return telegramChatId; }
    @JsonIgnore public String getTelegramCodigo() { return telegramCodigo; }
    @JsonIgnore public Instant getTelegramCodigoExpira() { return telegramCodigoExpira; }
}
