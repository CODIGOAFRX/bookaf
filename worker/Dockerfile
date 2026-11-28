# Imagen del contenedor de la demo. El jar se construye antes con Maven y se copia aquí
# (lo hace deploy.ps1), así la imagen no necesita Maven ni el código fuente.
FROM eclipse-temurin:21-jre

RUN useradd --system --uid 10001 bookaf
WORKDIR /app
COPY app.jar /app/app.jar
USER bookaf

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
