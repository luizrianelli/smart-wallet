package br.com.smartwallet;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Conselho da IA para um mês, guardado para não gastar outra consulta com os mesmos dados. */
@Entity @Table(name="analises_financeiras")
public class AnaliseFinanceira {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    @Column(nullable=false)
    private Long usuarioId;
    @Column(nullable=false, length=7)
    private String mes;
    /** Hash dos dados enviados à IA: se nada mudou, a análise é reaproveitada. */
    @Column(nullable=false, length=64)
    private String fingerprint;
    @JdbcTypeCode(SqlTypes.LONGVARCHAR) @Column(nullable=false, columnDefinition="LONGTEXT")
    private String conselho;
    @JdbcTypeCode(SqlTypes.TIMESTAMP) @Column(nullable=false)
    private Instant criadaEm;

    protected AnaliseFinanceira() {}

    public AnaliseFinanceira(Long usuarioId,String mes,String fingerprint,String conselho) {
        this.usuarioId=usuarioId;
        this.mes=mes;
        this.fingerprint=fingerprint;
        this.conselho=conselho;
        this.criadaEm=Instant.now();
    }

    public Long getId() { return id; }
    public Long getUsuarioId() { return usuarioId; }
    public String getMes() { return mes; }
    public String getFingerprint() { return fingerprint; }
    public String getConselho() { return conselho; }
    public Instant getCriadaEm() { return criadaEm; }
}
