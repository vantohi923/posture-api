# Ziua 10: aplicația împachetată într-o imagine Docker (pasul spre AWS).
# „Multi-stage”: etapa 1 compilează cu JDK-ul complet, etapa 2 păstrează doar ce trebuie ca să ruleze.

# ---- Etapa 1: build ----
FROM eclipse-temurin:17-jdk AS build
WORKDIR /app

# Întâi doar pom.xml + Maven Wrapper: dependențele se descarcă o dată și rămân în cache
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -q dependency:go-offline

# Apoi codul sursă și construiesc fișierul .jar (testele le rulez separat, cu ./mvnw test)
COPY src src
RUN ./mvnw -q package -DskipTests

# ---- Etapa 2: rulare ----
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
