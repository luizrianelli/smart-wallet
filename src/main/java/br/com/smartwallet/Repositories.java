package br.com.smartwallet;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

interface UsuarioRepository extends JpaRepository<Usuario,Long> {
    Optional<Usuario> findByEmail(String email);
    Optional<Usuario> findByTelegramChatId(Long chatId);
    Optional<Usuario> findByTelegramCodigo(String codigo);
}
interface AgendaRepository extends JpaRepository<DespesaAgendada,Long> {
    @Modifying(clearAutomatically=true,flushAutomatically=true) @Query("delete from DespesaAgendada a where a.usuarioId=:usuario")
    int excluirDoUsuario(@Param("usuario") Long usuario);
    List<DespesaAgendada> findByUsuarioIdOrderByIdAsc(Long usuarioId);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from DespesaAgendada a where a.id=:id and a.usuarioId=:usuario")
    Optional<DespesaAgendada> bloquear(@Param("id") Long id,@Param("usuario") Long usuario);
}
interface PagamentoRepository extends JpaRepository<PagamentoAgendado,Long> {
    @Modifying(clearAutomatically=true,flushAutomatically=true) @Query("delete from PagamentoAgendado p where p.agendaId in (select a.id from DespesaAgendada a where a.usuarioId=:usuario)")
    int excluirDoUsuario(@Param("usuario") Long usuario);
    Optional<PagamentoAgendado> findByAgendaIdAndVencimento(Long agendaId,LocalDate vencimento);
    @Query("select p from PagamentoAgendado p, DespesaAgendada a where p.agendaId=a.id and a.usuarioId=:usuario and p.vencimento between :inicio and :fim")
    List<PagamentoAgendado> noMes(@Param("usuario") Long usuario,@Param("inicio") LocalDate inicio,@Param("fim") LocalDate fim);
}
interface TransacaoRepository extends JpaRepository<Transacao,Long> {
    @Modifying(clearAutomatically=true,flushAutomatically=true) @Query("delete from Transacao t where t.usuarioId=:usuario")
    int excluirDoUsuario(@Param("usuario") Long usuario);
    Optional<Transacao> findByIdAndUsuarioId(Long id,Long usuarioId);
    List<Transacao> findByUsuarioIdAndDataGreaterThanEqualAndDataLessThanOrderByDataAscIdAsc(Long usuarioId,LocalDate inicio,LocalDate fim);
    @Query("select distinct t.categoria from Transacao t where t.usuarioId=:usuario and t.data>=:desde")
    List<String> categoriasDesde(@Param("usuario") Long usuario,@Param("desde") LocalDate desde);
    @Query("select coalesce(sum(t.valor),0) from Transacao t where t.usuarioId=:usuario and t.data<:fim")
    BigDecimal totalAntesDe(@Param("usuario") Long usuario,@Param("fim") LocalDate fim);
}
interface ReceitaRepository extends JpaRepository<Receita,Long> {
    @Modifying(clearAutomatically=true,flushAutomatically=true) @Query("delete from Receita r where r.usuarioId=:usuario")
    int excluirDoUsuario(@Param("usuario") Long usuario);
    Optional<Receita> findByIdAndUsuarioId(Long id,Long usuarioId);
    List<Receita> findByUsuarioIdAndDataGreaterThanEqualAndDataLessThanOrderByDataAscIdAsc(Long usuarioId,LocalDate inicio,LocalDate fim);
    @Query("select coalesce(sum(r.valor),0) from Receita r where r.usuarioId=:usuario and r.data<:fim")
    BigDecimal totalAntesDe(@Param("usuario") Long usuario,@Param("fim") LocalDate fim);
}
interface MetaRepository extends JpaRepository<MetaFinanceira,Long> {
    @Modifying(clearAutomatically=true,flushAutomatically=true) @Query("delete from MetaFinanceira m where m.usuarioId=:usuario")
    int excluirDoUsuario(@Param("usuario") Long usuario);
    Optional<MetaFinanceira> findByIdAndUsuarioId(Long id,Long usuarioId);
    List<MetaFinanceira> findByUsuarioIdOrderByPrazoAscIdAsc(Long usuarioId);
    @Modifying(clearAutomatically=true,flushAutomatically=true)
    @Query("update MetaFinanceira m set m.valorAtual=m.valorAtual+:valor where m.id=:id and m.usuarioId=:usuario and m.valorAtual<=:limite")
    int adicionarValor(@Param("id") Long id,@Param("usuario") Long usuario,
        @Param("valor") BigDecimal valor,@Param("limite") BigDecimal limite);
}
interface AnaliseRepository extends JpaRepository<AnaliseFinanceira,Long> {
    @Modifying(clearAutomatically=true,flushAutomatically=true) @Query("delete from AnaliseFinanceira a where a.usuarioId=:usuario")
    int excluirDoUsuario(@Param("usuario") Long usuario);
    Optional<AnaliseFinanceira> findFirstByUsuarioIdAndMesAndFingerprintOrderByCriadaEmDesc(Long usuarioId,String mes,String fingerprint);
}
