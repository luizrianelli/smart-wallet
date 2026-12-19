package br.com.smartwallet;

import jakarta.persistence.*;

/** Uma receita: dinheiro que entrou na carteira. */
@Entity @Table(name="receitas")
public class Receita extends Lancamento {
    protected Receita() {}

    public Receita(Long usuarioId) { super(usuarioId); }
}
