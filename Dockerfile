FROM gradle:9.9.1-jdk25 AS build

WORKDIR /workspace
COPY . .
RUN ./gradlew bootJar --no-daemon

FROM eclipse-temurin:25-jre

LABEL org.opencontainers.image.title="BoletoPaymentLab" \
      org.opencontainers.image.description="Boleto Payment Lab REST API"

WORKDIR /opt/boleto-payment-lab
COPY --from=build --chown=10001:10001 /workspace/build/libs/BoletoPaymentLab-0.0.1-SNAPSHOT.jar app.jar
# Mount point for the optional log volume, writable by the application user.
RUN install -d -o 10001 -g 10001 /var/log/boleto-payment-lab
USER 10001

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/opt/boleto-payment-lab/app.jar"]
