package br.com.smartwallet;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public final class Dtos {
    private Dtos() {}
    public record Cadastro(@NotBlank @Size(max=100) String nome,
        @NotBlank @Email @Size(max=254) String email,
        @NotBlank @Size(max=72) String senha) {}
    public record Login(@NotBlank @Email String email,@NotBlank @Size(max=72) String senha) {}
    public record SaldoInicial(@NotNull @Digits(integer=13,fraction=2) BigDecimal valor) {}
    public record Aporte(@NotNull @DecimalMin("0.01") @Digits(integer=13,fraction=2) BigDecimal valor) {}
    public record Token(String accessToken,String tokenType,long expiresIn) {}
    public record TrocaSenha(@NotBlank @Size(max=72) String senhaAtual,@NotBlank @Size(max=72) String novaSenha) {}
    public record ConfirmaSenha(@NotBlank @Size(max=72) String senha) {}
    public record Conta(String nome,String email,String moeda) {}
    public record Moeda(@NotBlank @Pattern(regexp="BRL|EUR|USD",message="Escolha Real, Euro ou Dólar.") String moeda) {}
    public record Despesa(@NotNull @DecimalMin("0.01") @Digits(integer=13,fraction=2) BigDecimal valor,
        @NotNull @PastOrPresent LocalDate data,@NotBlank @Size(max=250) String descricao,
        @NotBlank @Size(max=60) String categoria,@Pattern(regexp="[A-Za-z]{3}") String moeda) {
        public Despesa(BigDecimal valor,LocalDate data,String descricao,String categoria) { this(valor,data,descricao,categoria,null); }
    }
    public record Meta(@NotBlank @Size(max=100) String titulo,
        @NotNull @DecimalMin("0.01") @Digits(integer=13,fraction=2) BigDecimal valorAlvo,
        @NotNull @DecimalMin("0.00") @Digits(integer=13,fraction=2) BigDecimal valorAtual,
        @NotNull LocalDate prazo) {}
}
