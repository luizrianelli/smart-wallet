FROM maven:3.10.0-eclipse-temurin-27 AS build
WORKDIR /app
COPY pom.xml .
COPY src src
RUN mvn -B verify

# Extrai o jar em camadas e gera um arquivo CDS (Class Data Sharing): a JVM passa a carregar as
# classes já pré-processadas e o app sobe bem mais rápido em máquinas fracas (ex.: plano grátis do Render).
# O "treino" só inicializa o contexto do Spring, sem banco: Flyway desligado e Hibernate sem consultar metadados.
# Se o treino falhar, o build continua e o app apenas sobe sem o arquivo CDS.
FROM eclipse-temurin:17-jre AS optimize
WORKDIR /app
COPY --from=build /app/target/smart-wallet-1.0.0.jar smart-wallet.jar
RUN java -Djarmode=tools -jar smart-wallet.jar extract --destination extracted \
 && cd extracted \
 && (SPRING_PROFILES_ACTIVE=postgres \
     SPRING_FLYWAY_ENABLED=false \
     SPRING_JPA_DATABASE_PLATFORM=org.hibernate.dialect.PostgreSQLDialect \
     SPRING_JPA_PROPERTIES_HIBERNATE_BOOT_ALLOW_JDBC_METADATA_ACCESS=false \
     DB_URL=jdbc:postgresql://127.0.0.1:1/treino DB_USER=treino DB_PASSWORD=treino \
     JWT_SECRET=treino-cds-apenas-no-build-nao-usar-em-producao-0123456789 \
     timeout 600 java -XX:ArchiveClassesAtExit=app.jsa -Dspring.context.exit=onRefresh -jar smart-wallet.jar \
     || echo "Aviso: treino do CDS falhou; o app vai subir sem ele.") \
 && ls -la

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=optimize /app/extracted/ ./
USER 10001
EXPOSE 8080
# -XX:SharedArchiveFile usa o arquivo CDS se existir (sem ele, a JVM só avisa e segue).
# -XX:TieredStopAtLevel=1 reduz o trabalho de compilação na partida.
ENTRYPOINT ["java","-XX:SharedArchiveFile=app.jsa","-XX:TieredStopAtLevel=1","-jar","smart-wallet.jar"]
