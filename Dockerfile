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

# Ziua 18: serverul NU rulează ca root. Creez un grup și un utilizator de sistem „posture”
# (--system = fără parolă, fără login, doar pentru servicii). Dacă cineva ar sparge aplicația,
# ar avea doar drepturile acestui utilizator, nu pe ale lui root.
RUN groupadd --system posture && useradd --system --gid posture --no-create-home posture

WORKDIR /app
# --chown = fișierul aparține utilizatorului posture; chmod 440 = r--r----- (doar citire, fără scriere)
COPY --from=build --chown=posture:posture /app/target/*.jar app.jar
RUN chmod 440 app.jar

USER posture
EXPOSE 8080

# Forma ["java", ...] (exec form): java e procesul cu PID 1 în container și primește DIRECT
# semnalul SIGTERM de la „docker stop”. Cu forma „java -jar app.jar” (shell form) semnalul
# ar ajunge la /bin/sh, nu la java, iar serverul ar fi omorât cu SIGKILL după 10 s.
ENTRYPOINT ["java", "-jar", "app.jar"]
