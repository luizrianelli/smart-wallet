package br.com.smartwallet;

import jakarta.persistence.*;

/** Uma despesa: dinheiro que saiu da carteira. */
@Entity @Table(name="transacoes")
public class Transacao extends Lancamento {
    protected Transacao() {}

    public Transacao(Long usuarioId) { super(usuarioId); }
}
