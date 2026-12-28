# posture-api

[![CI](https://github.com/vantohi923/posture-api/actions/workflows/ci.yml/badge.svg)](https://github.com/vantohi923/posture-api/actions/workflows/ci.yml)

Server REST în **Java (Spring Boot)** pentru proiectul [posture-monitor-ml](https://github.com/vantohi923/posture-monitor-ml).

Aplicația de pe laptop (Python) recunoaște postura din camera web. Acest server **primește evenimentele** de la ea, le **salvează** în PostgreSQL și **calculează statistici** (de exemplu: „azi ai stat cocoșat 47 de minute, adică 24% din timp”).

> **Stadiu:** Zilele 0–25 ✅ — **deploy automat**: la un push pe `main`, CI-ul publică imaginea, iar serverul din AWS o preia singur în ≤5 minute; **backup zilnic** al bazei de date (cron) · — **online: [https://posture-vali.duckdns.org/swagger-ui.html](https://posture-vali.duckdns.org/swagger-ui.html)** · dashboard: **[posture-dashboard-sage.vercel.app](https://posture-dashboard-sage.vercel.app)** · **rulează în AWS** (EC2, Ubuntu 24.04, regiunea Stockholm), din imaginea publicată în ghcr.io ([deploy/](deploy/));  **securitate**: scrierile (`POST`, `PUT`, `PATCH`, `DELETE`) cer o **cheie API** în headerul `X-API-Key` (altfel `401`), `/actuator/health` nu mai arată detalii. **CI/CD cu GitHub Actions**: la fiecare push rulează automat testele, ShellCheck și build-ul imaginii Docker ([.github/workflows/ci.yml](.github/workflows/ci.yml)); dacă totul trece, imaginea e **publicată automat** în GitHub Container Registry: `docker pull ghcr.io/vantohi923/posture-api`.
>
> Pe lângă asta: API complet (sesiuni, evenimente, statistici, setări), erori clare, **26 de teste** care trec, schema bazei scrisă de mână în SQL (Flyway: constrângeri, indecși, view), statistici calculate în SQL (`GROUP BY`), 23 de interogări de exersat în [sql/interogari.sql](sql/interogari.sql), **scripturi bash** pentru pornire/oprire, backup, raport și monitorizare ([scripts/](scripts/)), serverul rulează în Docker fără root și se oprește curat la `SIGTERM`, Swagger, Docker, CORS pentru [posture-dashboard](https://github.com/vantohi923/posture-dashboard) (React); `app.py` din proiectul ML trimite deja datele. Urmează: deploy pe AWS.

### Cum rulează în producție

```mermaid
flowchart LR
    D["git push pe main"] --> CI["GitHub Actions<br/>26 de teste, ShellCheck,<br/>imagine Docker"]
    CI -- "push" --> R[("ghcr.io")]
    subgraph EC2["AWS EC2 · Ubuntu 24.04 · Stockholm"]
        T["timer systemd<br/>la 5 minute: update.sh"] -- "docker compose pull" --> R
        N["nginx :443<br/>HTTPS Let's Encrypt"] --> A["posture-api<br/>127.0.0.1:8080"]
        A --> P[("PostgreSQL<br/>fără port public")]
        C["cron 03:15<br/>backup.sh"] --> P
    end
    U["dashboard (Vercel)<br/>app.py (laptop)"] -- "https" --> N
```

Explicația fiecărei clase, pe înțelesul unui începător: **[COD_EXPLICAT.md](COD_EXPLICAT.md)**.

---

## Cum se leagă de proiectul ML

```mermaid
flowchart LR
    A(("app.py<br/>Python")) -- "perioade de postură<br/>(fără imagini!)" --> B(("posture-api<br/>Java"))
    B -- "salvează" --> C[("PostgreSQL")]
    B -- "pragul alertei" --> A
    D(("browser /<br/>Swagger")) -- "statistici" --> B
```

- **Imaginile nu părăsesc niciodată laptopul.** Pe server ajung doar perioade de forma:
  ```json
  { "posture": "cocosat", "startedAt": "2027-01-10T14:32:05", "durationSeconds": 42 }
  ```
- Python trimite o perioadă **când se schimbă postura** (nu la fiecare cadru), deci câteva cereri pe minut, nu 30 pe secundă.
- Legătura merge **în ambele sensuri**: la pornire, `app.py` citește de pe server după câte secunde să dea alerta.
- Dacă serverul e oprit, `app.py` merge normal, doar că nu salvează statisticile.

---

## Regulile codului: nivel junior, ușor de explicat

Scopul e un cod pe care **îl pot explica rând cu rând la interviu**, nu cel mai „deștept” cod posibil.

| Folosim ✅ | Evităm ❌ (și de ce) |
|---|---|
| clase simple cu câmpuri, constructori, getteri și setteri scriși de mână | **Lombok** (`@Data`, `@Builder`) — ascunde cod, nu mai vezi ce se întâmplă |
| `record` pentru datele primite/trimise (DTO) | **MapStruct** și alte biblioteci de conversie automată |
| 3 straturi clare: `controller → service → repository` | arhitecturi complicate (hexagonal, CQRS, microservicii) |
| un `for` obișnuit când e mai clar decât un stream lung | lanțuri lungi de `stream().map().filter().collect(...)` |
| excepții simple + un singur `@RestControllerAdvice` | ierarhii mari de excepții |
| un singur modul Maven | multi-module, Spring Cloud, programare reactivă (WebFlux) |

**Denumiri:** clasele, metodele și URL-urile sunt în **engleză** (așa se scrie în firme), iar comentariile și documentația sunt în **română**.

---

## Cele 3 straturi

```
cerere HTTP (de la Python sau din browser)
   │
   ▼
Controller   → „recepția”: primește cererea, verifică datele (@Valid), întoarce JSON
   │
   ▼
Service      → „bucătăria”: regulile aplicației (ex. nu adaugi evenimente într-o sesiune închisă)
   │
   ▼
Repository   → „depozitul”: citește și scrie în baza de date (Spring scrie singur SQL-ul)
   │
   ▼
PostgreSQL
```

---

## Structura

```
src/main/java/com/vantohi/posture_api/
├── controller/   PingController, SessionController, PostureEventController, StatsController, SettingsController
├── service/      SessionService, PostureEventService, StatsService, SettingsService
├── repository/   SessionRepository, PostureEventRepository (SQL scris de mână), SettingsRepository, SessionSummaryRepository
├── model/        Session, PostureEvent, Settings  (@Entity = tabele);  SessionSummary  (view, doar citire)
├── dto/          PostureEventRequest, PostureEventsRequest, DailyStatsResponse, SettingsRequest
├── exception/    NotFoundException, SessionEndedException, BadRequestException, GlobalExceptionHandler
└── config/       CorsConfig  (dashboard-ul React de pe :5173 are voie să ceară date)

src/main/resources/db/migration/                                (Flyway: schema bazei, scrisă de mână)
├── V1__creare_tabele.sql            CREATE TABLE + PRIMARY KEY / FOREIGN KEY cu nume
├── V2__constrangeri_si_indecsi.sql  CHECK-uri (postură, durată, prag 1-600) + 2 indecși
└── V3__view_rezumat_sesiuni.sql     VIEW session_summary (LEFT JOIN + GROUP BY + CASE)

sql/interogari.sql                   23 de interogări de exersat, în ordinea laboratoarelor de BD

scripts/                             (Linux / bash, în stilul laboratoarelor de Sisteme de Operare)
├── posture.sh    start | stop | status | logs | errors | export   (comanda principală)
├── backup.sh     pg_dump | gzip, păstrează ultimele N copii, log      (+ cron)
├── restore.sh    reface baza dintr-o copie (implicit într-o bază separată)
├── raport.sh     raport din CSV cu grep / awk / sort / uniq            (filtru: citește din pipe)
└── monitor.sh    verifică serverul la fiecare N s; prinde SIGINT / SIGTERM cu trap

src/test/java/com/vantohi/posture_api/
├── service/      SessionServiceTest, StatsServiceTest           (teste unitare, cu Mockito)
├── ApiIntegrationTest                                          (toată aplicația + bază H2 în memorie)
└── DatabaseTest                                                (migrări, constrângeri, GROUP BY, view, tranzacție)
```

## Tabelele

```
sessions                     posture_events                         settings
─────────────                ──────────────────────                 ───────────────────
id            PK  ◄──────┐   id               PK                    id                 PK (mereu 1)
started_at               └── session_id       FK                    alert_after_seconds
ended_at (null = deschisă)   posture          CHECK drept/cocosat/aplecat      CHECK 1..600
                             started_at       INDEX
                             duration_seconds CHECK >= 0

VIEW session_summary = sessions LEFT JOIN posture_events, grupat pe sesiune:
     id, started_at, ended_at, event_count, total_seconds, bad_seconds
```

O sesiune are **multe** evenimente (`@ManyToOne` în `PostureEvent`, cheia străină `posture_events_session_id_fk`).

Tabelele **nu** le mai creează Hibernate: le creează **Flyway** din fișierele `.sql` din `db/migration`, în ordine (V1, V2, V3), câte o singură dată. Hibernate doar verifică la pornire că se potrivesc cu clasele Java (`ddl-auto=validate`).

---

## Endpoint-urile

> **Ziua 22:** tot ce **modifică** date (`POST`, `PUT`, `PATCH`, `DELETE`) cere headerul `X-API-Key: <cheia>`; fără el, sau cu o cheie greșită → `401 Unauthorized`. Citirile (`GET`) sunt libere. Cheia vine din variabila de mediu `API_KEY`; local, fără variabilă, e `cheie-locala-doar-pentru-dezvoltare`. În Swagger: butonul **Authorize**.

| Metodă | URL | Ce face | Răspuns |
|---|---|---|---|
| `GET` | `/api/ping` | test rapid | `pong` |
| `POST` | `/api/sessions` | începe o sesiune | `201` + sesiunea |
| `GET` | `/api/sessions` | toate sesiunile, cele mai noi primele | `200` |
| `GET` | `/api/sessions/{id}` | o sesiune | `200` / `404` |
| `PATCH` | `/api/sessions/{id}/end` | închide sesiunea | `200` / `404` / `409` dacă e deja închisă |
| `POST` | `/api/sessions/{id}/events` | adaugă perioade de postură (în lot) | `201` / `400` / `404` / `409` |
| `GET` | `/api/sessions/{id}/events` | perioadele unei sesiuni | `200` / `404` |
| `GET` | `/api/sessions/summary` | rezumatul fiecărei sesiuni (din view): nr. perioade, total, procent greșit | `200` |
| `DELETE` | `/api/sessions/{id}` | șterge sesiunea și perioadele ei (într-o tranzacție) | `204` / `404` |
| `GET` | `/api/stats/daily?date=2027-01-10` | secunde pe fiecare postură + procent de postură greșită | `200` |
| `GET` | `/api/stats/days?from=2027-01-04&to=2027-01-10` | aceleași statistici pentru fiecare zi din interval (max. 31), un singur `SELECT ... GROUP BY` | `200` / `400` |
| `GET` | `/api/settings` | pragul alertei | `200` |
| `PUT` | `/api/settings` | schimbă pragul (1–600 s) | `200` / `400` |
| `GET` | `/actuator/health` | starea serverului (inclusiv baza de date), doar `UP` / `DOWN`, fără detalii | `200` / `503` |
| — | `/swagger-ui.html` | **pagină din care poți încerca toate endpoint-urile** | — |

Exemplu de statistici:

```json
{ "date": "2026-12-22",
  "secondsPerPosture": { "drept": 375, "cocosat": 120, "aplecat": 0 },
  "totalSeconds": 495,
  "badPosturePercent": 24.2 }
```

Toate erorile au aceeași formă, de exemplu:

```json
{ "error": "events[0].posture: posture trebuie sa fie drept, cocosat sau aplecat" }
```

---

## Rulare

Cerințe: **Java 17+** (Maven nu trebuie instalat, vine `mvnw` în proiect) și **Docker Desktop** pornit.

**Varianta 1 — pentru lucru zilnic** (baza de date în Docker, serverul din terminal):

```powershell
cd E:\An3\posture-api
docker compose up -d          # pornește doar PostgreSQL (portul 5433)
.\mvnw spring-boot:run        # pornește serverul pe portul 8080
```

**Varianta 2 — totul în Docker** (cum va rula pe AWS):

```powershell
docker compose --profile app up -d --build
```

Apoi deschide <http://localhost:8080/swagger-ui.html>.

**Cu proiectul ML:** pornești serverul, apoi în `ProiectML` rulezi `python src/app.py` → în consolă apare `Conectat la posture-api, sesiunea N`. După ce stai puțin în fața camerei, vezi statisticile la <http://localhost:8080/api/stats/daily>.

**Teste** (nu au nevoie de Docker, folosesc baza H2 în memorie):

```powershell
.\mvnw test
```

**Baza de date, direct în SQL** (ca în laborator, dar PostgreSQL):

```powershell
docker exec -it posture-db psql -U posture -d posture
```

În `psql`: `\dt` (tabelele), `\d posture_events` (coloane, constrângeri, indecși), `\dv` (view-urile), `\q` (ieșire). Interogările de exersat sunt în [sql/interogari.sql](sql/interogari.sql).

**Cu scripturile Linux** (în Git Bash pe Windows, sau în terminalul unui Linux / WSL):

```bash
./scripts/posture.sh start                        # baza + serverul în Docker; așteaptă până e gata
./scripts/posture.sh status                       # containere, UP/DOWN, procesele din container
./scripts/posture.sh export | ./scripts/raport.sh # raport în terminal, prin pipe
./scripts/backup.sh -k 7                          # copie comprimată în backups/, păstrează ultimele 7
./scripts/monitor.sh -i 5                         # verificare la 5 s; Ctrl+C = oprire curată, cu rezumat
./scripts/posture.sh stop                         # SIGTERM -> Spring termină cererile, apoi se oprește
```

Fiecare script are `-h` / `help`. Folderele `backups/` și `logs/` nu intră în Git (conțin date).

**Din imaginea publicată** (fără cod sursă, fără Java, fără Maven; doar Docker), cu baza pornită de `docker compose up -d`:

```bash
docker pull ghcr.io/vantohi923/posture-api:latest
docker run --rm -p 8083:8080 --network posture-api_default \
  -e DB_URL=jdbc:postgresql://postgres:5432/posture \
  ghcr.io/vantohi923/posture-api:latest
# -> http://localhost:8083/actuator/health
```

În loc de `latest` poate fi o versiune exactă, de ex. `sha-75d2fb5` (lista: pagina repository-ului → **Packages**).

Oprire: `Ctrl + C` pentru server, `docker compose down` pentru baza de date (datele rămân salvate în volumul `posture-data`).

> Portul bazei de date e **5433**, nu 5432 (implicit), pentru că 5432 e folosit de alt proiect pe același calculator.

---

## Planul pe zile

| Zi | Ce am făcut | Ce am învățat | Stadiu |
|---|---|---|---|
| **0** | proiect generat cu Spring Initializr, pornit, `/actuator/health` | structura unui proiect Spring Boot, Maven Wrapper | ✅ |
| **1** | primul endpoint: `GET /api/ping` | `@RestController`, `@GetMapping` | ✅ |
| **2** | PostgreSQL în Docker + conectare | Docker Compose, `application.properties`, JPA | ✅ |
| **3** | `Session`: entitate, repository, service, controller | `@Entity`, `JpaRepository`, cele 3 straturi | ✅ |
| **4** | `PostureEvent`: perioade de postură într-o sesiune | `@ManyToOne`, DTO cu `record`, `@Valid` | ✅ |
| **5** | erori clare: 400, 404, 409 | excepții, `@RestControllerAdvice`, coduri HTTP | ✅ |
| **6** | statistici pe zi | metode de interogare din numele metodei, agregare cu `for` | ✅ |
| **7** | `Settings`: pragul alertei, citit de `app.py` | `GET` + `PUT`, un singur rând în tabel | ✅ |
| **8** | 12 teste: unitare (Mockito) și de integrare (MockMvc + H2), inclusiv CORS | de ce testăm, mock vs. test de integrare | ✅ |
| **9** | `app.py` trimite perioadele la server ([client_api.py](https://github.com/vantohi923/posture-monitor-ml/blob/main/src/client_api.py)) | legătura Python ↔ Java prin HTTP (`requests`) | ✅ |
| **10** | Swagger UI + `Dockerfile` + rulare totul în Docker | OpenAPI, imagini Docker multi-stage | ✅ |
| **11** | schema bazei scrisă de mână: migrări **Flyway**, constrângeri cu nume (PK, FK, CHECK), indecși | DDL, constrângeri de integritate, de ce `ddl-auto=update` nu e bun în producție | ✅ |
| **12** | statisticile calculate în **SQL** (`GROUP BY`, `SUM`), endpoint `/api/stats/days` | `@Query(nativeQuery = true)`, parametri `:from`, agregare în bază, nu în Java | ✅ |
| **13** | **VIEW** `session_summary` (`LEFT JOIN`) + `DELETE` sesiune în **tranzacție** | view-uri, `LEFT` vs `INNER JOIN`, `@Transactional`, COMMIT / ROLLBACK | ✅ |
| **14** | 23 de interogări în `sql/interogari.sql` + 8 teste noi pentru partea de bază de date (20 în total) | subinterogări, `EXISTS`, `WITH`, `HAVING`, `EXCEPT`, `SAVEPOINT`, `EXPLAIN` | ✅ |
| **15** | `scripts/posture.sh`: pornire, oprire, stare, loguri, export CSV | scripturi bash: argumente (`$1`, `$#`, `shift`), `case`, funcții, coduri de ieșire, `stdout` vs `stderr` | ✅ |
| **16** | `backup.sh` + `restore.sh`: `pg_dump` comprimat, păstrarea ultimelor N copii, `cron` | `getopts`, pipe-uri, `gzip`, `date`, `chmod 600/700`, `set -o pipefail`, confirmare cu `read` | ✅ |
| **17** | `raport.sh`: raport din CSV doar cu unelte Linux | `grep -E` (regex), `awk`, `cut`, `sort`, `uniq -c`, `head`, `wc`, stdin, `mktemp` | ✅ |
| **18** | `monitor.sh` cu `trap`; oprire curată la `SIGTERM`; Docker fără root; `healthcheck`; LF în `.gitattributes`; ShellCheck | semnale (`SIGINT`, `SIGTERM`, `SIGKILL`), PID, procese în fundal, utilizatori și permisiuni | ✅ |
| **19** | **CI** cu GitHub Actions: la fiecare push, testele Java (`mvnw verify`) și scripturile bash (`bash -n`, ShellCheck, bitul `x`), în paralel | ce e CI, fișier YAML, `on`, `jobs`, `steps`, `runs-on`, `uses` vs `run`, cache Maven, `permissions`, `concurrency` | ✅ |
| **20** | jobul **Docker**: construiește imaginea doar dacă testele trec și verifică că nu rulează ca root; insigna „CI passing” în README | `needs` (ordinea joburilor), Buildx, cache pentru straturi, `if: failure()`, artefacte | ✅ |
| **21** | **CD**: după teste și ShellCheck, imaginea e publicată automat în **GitHub Container Registry** (`ghcr.io/vantohi923/posture-api`), cu etichetele `latest` și `sha-<commit>`; verificat: descărcată și pornită pe alt port, legată de baza reală | CI vs CD, registry de imagini, `GITHUB_TOKEN`, `permissions: packages: write`, tag-uri, rollback | ✅ |
| **22** | **cheie API**: un filtru cere `X-API-Key` la scrieri (`401` altfel), comparată în timp constant; serverul nu pornește cu cheie goală; `health` fără detalii; butonul „Authorize” în Swagger; `app.py` și dashboard-ul trimit cheia; 6 teste noi (26 în total) | filtre servlet (`OncePerRequestFilter`), 401 vs 403, secrete în variabile de mediu, timing attack, CORS + headere proprii, de ce o cheie nu poate sta în React | ✅ |
| **23** | **AWS EC2**: server Ubuntu 24.04 (t3.micro, Stockholm), Security Group (SSH doar de la IP-ul meu, 80/443 public), disc criptat, MFA pe cont, limită de cheltuieli; pe server: `apt upgrade`, swap 2 GB, Docker; aplicația pornită cu [deploy/docker-compose.yml](deploy/docker-compose.yml) din imaginea ghcr.io, secrete generate cu `openssl` în `.env` (`chmod 600`), porturi doar pe `127.0.0.1` | EC2, AMI, tipuri de instanțe, Security Groups, chei SSH, IP public vs privat, EBS, swap, `systemctl`, grupuri Linux, MFA/TOTP, least privilege | ✅ |
| **24** | **Elastic IP** (adresă fixă), subdomeniu gratuit **DuckDNS** (`posture-vali.duckdns.org`), **nginx** ca reverse proxy (80/443 → `127.0.0.1:8080`), **HTTPS** cu Let's Encrypt (certbot, redirect HTTP → HTTPS, reînnoire automată cu timer systemd) | DNS, reverse proxy, TLS/certificate, `X-Forwarded-*`, mixed content, `nginx -t`, `systemctl reload` | ✅ |
| **25** | **deploy automat** („pull”): pe server, un **timer systemd** rulează [deploy/update.sh](deploy/update.sh) la 5 minute: `docker compose pull`, recreează containerul doar dacă imaginea e nouă, verifică `health` = UP, șterge imaginile vechi; **backup zilnic** cu `cron` (03:15, ultimele 7 copii); totul instalat cu un singur script, [deploy/install.sh](deploy/install.sh) (idempotent); fusul orar al serverului și al JVM-ului = Europe/Bucharest | push vs pull deploy, systemd (`.service`, `.timer`, `daemon-reload`, `journalctl`), cron, idempotență, fusuri orare (bug găsit în producție), SIGPIPE + `pipefail` (prins de ShellCheck) | ✅ |

---

## Ce am observat / probleme rezolvate

| Problemă | Cauză | Rezolvare |
|---|---|---|
| `docker compose up` → `failed to connect to the docker API` | Docker Desktop era oprit / WSL blocat (`0x80072746`) | `wsl --shutdown`, apoi repornit Docker Desktop |
| `port is already allocated` pe 5432 | alt proiect folosea deja PostgreSQL pe 5432 | baza acestui proiect pe **5433** |
| `exec format error` la pornirea PostgreSQL | imaginea s-a descărcat corupt când discul C: era plin | eliberat spațiu, folosit `postgres:17-alpine` |
| `Syntax error ... AS [*]day` în teste | `day` e cuvânt rezervat în H2 | alias redenumit în `stat_day` |
| baza veche avea deja tabelele (create de Hibernate) | Flyway vrea, implicit, o bază goală | `baseline-on-migrate=true`: baza veche e „la V1”, rulează doar V2 și V3; datele rămân |
| dashboard-ul ar fi primit „eroare CORS” în loc de 401 | CORS se aplică după filtrul cheii, deci răspunsul 401 nu avea antetul CORS | filtrul pune el `Access-Control-Allow-Origin` pe 401 (testat în `ApiKeyTest`) |
| `monitor.sh` arăta `DOWN` deși serverul mergea (Git Bash) | `curl -o /dev/null`: curl-ul de Windows nu știe ce e `/dev/null` | durata cererii citită din răspuns (`-w`), fără `/dev/null` |
| în producție, sesiunea apărea „ieri 23:54” deși era azi 01:54 | containerul Java rula în **UTC**, iar `app.py` trimite ora României (UTC+2): două fusuri orare amestecate | `-Duser.timezone=Europe/Bucharest` în `deploy/docker-compose.yml` (varianta „de manual”: totul în UTC, convertit doar la afișare) |
| ShellCheck: `curl \| grep -q` cu `pipefail` | `grep -q` se oprește la prima potrivire, `curl` primește SIGPIPE, iar pipe-ul raportează eroare deși serverul e UP | răspunsul pus întâi într-o variabilă, apoi `grep -q <<< "$response"` |
| un fișier scris pe Windows avea terminația `CRLF` | pe Linux: `/bin/bash^M: bad interpreter` | `.gitattributes`: `*.sh text eol=lf` |
| testele ar fi avut nevoie de Docker | testele foloseau baza reală | în teste, bază **H2 în memorie** (`src/test/resources/application.properties`) |

---

## Tehnologii

| Ce | Versiune | Pentru ce |
|---|---|---|
| Java | 17 | limbajul |
| Spring Boot | 4.2.1 | framework-ul pentru server |
| Spring Web MVC | — | endpoint-uri REST |
| Spring Data JPA + Hibernate | — | lucrez cu obiecte Java, Spring scrie SQL-ul |
| PostgreSQL | 17 (Docker) | baza de date |
| Flyway | — | schema bazei în fișiere `.sql` versionate (migrări) |
| Bash + utilitare Linux | — | scripturi de operare: `grep`, `awk`, `sort`, `curl`, `pg_dump`, `gzip`, `cron`, `trap` |
| ShellCheck | — | verificarea automată a scripturilor bash |
| GitHub Actions | — | CI/CD: teste, ShellCheck, build Docker și publicarea imaginii la fiecare push |
| GitHub Container Registry (ghcr.io) | — | locul unde e publicată imaginea Docker |
| Validation | — | verificarea datelor primite (`@NotNull`, `@Pattern`, `@Positive`) |
| Actuator | — | `/actuator/health`, util la deploy |
| springdoc-openapi | 3.3.0 | Swagger UI |
| JUnit 5, Mockito, MockMvc, H2 | — | teste (26) |
| Docker, Docker Compose | — | baza de date și aplicația în containere |
