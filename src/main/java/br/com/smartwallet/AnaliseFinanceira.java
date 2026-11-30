package br.com.smartwallet;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity @Table(name="analises_financeiras")
public class AnaliseFinanceira {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @Column(nullable=false) public Long usuarioId;
    @Column(nullable=false, length=7) public String mes;
    @Column(nullable=false, length=64) public String fingerprint;
    @JdbcTypeCode(SqlTypes.LONGVARCHAR) @Column(nullable=false, columnDefinition="LONGTEXT") public String conselho;
    @JdbcTypeCode(SqlTypes.TIMESTAMP) @Column(nullable=false) public Instant criadaEm;
}
