# Enmascarador de Datos en BD - imagen para Railway (o cualquier plataforma con Docker)
# Etapa 1: compilación con Maven y JDK 17
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
# Checkstyle (estándar de programación) se ejecuta en cada build y necesita su configuración
COPY config ./config
RUN mvn -B -q package -DskipTests

# Etapa 2: Apache Tomcat 10.1 (Jakarta EE 10) con JRE 17
FROM tomcat:10.1-jre17-temurin
RUN rm -rf /usr/local/tomcat/webapps/* \
    && useradd --system --uid 10001 --home /data enmascarador \
    && mkdir -p /data \
    && chown -R enmascarador /data /usr/local/tomcat/conf /usr/local/tomcat/logs /usr/local/tomcat/work /usr/local/tomcat/temp /usr/local/tomcat/webapps
COPY --from=build --chown=enmascarador /app/target/enmascarador.war /usr/local/tomcat/webapps/ROOT.war

# DATA_DIR guarda la BD interna SQLite (si no se usa PostgreSQL), la BD demo y los logs.
# En Railway monte un volumen en /data para conservarlos entre despliegues.
ENV DATA_DIR=/data \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -Djava.security.egd=file:/dev/urandom"
USER enmascarador
EXPOSE 8080

# Railway asigna el puerto en la variable PORT
CMD ["sh", "-c", "sed -i \"s/port=\\\"8080\\\"/port=\\\"${PORT:-8080}\\\"/\" /usr/local/tomcat/conf/server.xml && exec catalina.sh run"]
