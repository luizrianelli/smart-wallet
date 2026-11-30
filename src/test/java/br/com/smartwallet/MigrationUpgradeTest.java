package br.com.smartwallet;

import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class MigrationUpgradeTest {
    @Test void atualizaAgendaAnteriorPreservandoPagamento()throws Exception{
        String url="jdbc:h2:mem:agenda_upgrade;MODE=MySQL;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url,"sa","").target("3").load().migrate();
        try(var c=DriverManager.getConnection(url,"sa","");var s=c.createStatement()){
            s.executeUpdate("INSERT INTO usuarios(nome,email,senha_hash) VALUES ('Anterior','agenda-old@example.com','hash')");
            s.executeUpdate("INSERT INTO transacoes(usuario_id,valor,data,descricao,categoria) VALUES (1,50,'2024-01-01','Teste','Lazer')");
            s.executeUpdate("INSERT INTO despesas_agendadas(usuario_id,descricao,categoria,tipo,valor,juros,primeiro_vencimento,parcelas) VALUES (1,'Teste','Lazer','MENSAL',50,0,'2024-01-01',1)");
            s.executeUpdate("INSERT INTO pagamentos_agendados(agenda_id,vencimento,transacao_id) VALUES (1,'2024-01-01',1)");
        }
        Flyway.configure().dataSource(url,"sa","").load().migrate();
        try(var c=DriverManager.getConnection(url,"sa","");var s=c.createStatement();var r=s.executeQuery("SELECT a.natureza,p.transacao_id,p.receita_id FROM despesas_agendadas a JOIN pagamentos_agendados p ON a.id=p.agenda_id")){
            assertThat(r.next()).isTrue();assertThat(r.getString(1)).isEqualTo("DESPESA");assertThat(r.getLong(2)).isEqualTo(1);assertThat(r.getObject(3)).isNull();
        }
    }
    @Test void migracaoPreservaUsuariosDespesasMetasEConselhosExistentes() throws Exception {
        String url="jdbc:h2:mem:migration_upgrade;MODE=MySQL;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url,"sa","").target("1").load().migrate();
        try(var connection=DriverManager.getConnection(url,"sa","");var sql=connection.createStatement()) {
            sql.executeUpdate("INSERT INTO usuarios(nome,email,senha_hash) VALUES ('Anterior','anterior@example.com','hash-anterior')");
            sql.executeUpdate("INSERT INTO transacoes(usuario_id,valor,data,descricao,categoria) VALUES (1,89.90,'2020-02-10','Compra anterior','Alimentação')");
            sql.executeUpdate("INSERT INTO metas_financeiras(usuario_id,titulo,valor_alvo,valor_atual,prazo) VALUES (1,'Reserva anterior',1000,10,'2027-12-31')");
            sql.executeUpdate("INSERT INTO analises_financeiras(usuario_id,mes,fingerprint,conselho,criada_em) VALUES (1,'2020-02','hash','conselho anterior',CURRENT_TIMESTAMP)");
        }
        Flyway.configure().dataSource(url,"sa","").load().migrate();
        try(var connection=DriverManager.getConnection(url,"sa","");var sql=connection.createStatement()) {
            try(var rows=sql.executeQuery("SELECT saldo_inicial,senha_hash FROM usuarios WHERE id=1")) {
                assertThat(rows.next()).isTrue();assertThat(rows.getBigDecimal(1)).isEqualByComparingTo("0.00");
                assertThat(rows.getString(2)).isEqualTo("hash-anterior");
            }
            try(var rows=sql.executeQuery("SELECT valor,descricao FROM transacoes WHERE usuario_id=1")) {
                assertThat(rows.next()).isTrue();assertThat(rows.getBigDecimal(1)).isEqualByComparingTo("89.90");
                assertThat(rows.getString(2)).isEqualTo("Compra anterior");
            }
            try(var rows=sql.executeQuery("SELECT titulo FROM metas_financeiras WHERE usuario_id=1")) {
                assertThat(rows.next()).isTrue();assertThat(rows.getString(1)).isEqualTo("Reserva anterior");
            }
            try(var rows=sql.executeQuery("SELECT conselho FROM analises_financeiras WHERE usuario_id=1")) {
                assertThat(rows.next()).isTrue();assertThat(rows.getString(1)).isEqualTo("conselho anterior");
            }
            try(var rows=sql.executeQuery("SELECT COUNT(*) FROM receitas")) {rows.next();assertThat(rows.getInt(1)).isZero();}
        }
    }
}
