# posture-api

Server REST în **Java (Spring Boot)** pentru proiectul [posture-monitor-ml](https://github.com/vantohi923/posture-monitor-ml).

Aplicația de pe laptop (Python) recunoaște postura din camera web. Acest server **primește evenimentele** de la ea, le **salvează** în PostgreSQL și **calculează statistici** (de exemplu: „azi ai stat cocoșat 47 de minute, adică 24% din timp”).

> **Stadiu:** Zilele 0–10 ✅ — API complet (sesiuni, evenimente, statistici, setări), erori clare, 11 teste care trec, Swagger, Docker; `app.py` din proiectul ML trimite deja datele. Urmează: securitate (cheie API) și deploy pe AWS.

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
├── repository/   SessionRepository, PostureEventRepository, SettingsRepository
├── model/        Session, PostureEvent, Settings              (@Entity = tabele în baza de date)
├── dto/          PostureEventRequest, PostureEventsRequest, DailyStatsResponse, SettingsRequest
└── exception/    NotFoundException, SessionEndedException, GlobalExceptionHandler

src/test/java/com/vantohi/posture_api/
├── service/      SessionServiceTest, StatsServiceTest           (teste unitare, cu Mockito)
└── ApiIntegrationTest                                          (toată aplicația + bază H2 în memorie)
```

## Tabelele

```
sessions                     posture_events                         settings
─────────────                ──────────────────────                 ───────────────────
id            PK  ◄──────┐   id               PK                    id                 PK (mereu 1)
started_at               └── session_id       FK                    alert_after_seconds
ended_at (null = deschisă)   posture          drept/cocosat/aplecat
                             started_at
                             duration_seconds
```

O sesiune are **multe** evenimente (`@ManyToOne` în `PostureEvent`).

---

## Endpoint-urile

| Metodă | URL | Ce face | Răspuns |
|---|---|---|---|
| `GET` | `/api/ping` | test rapid | `pong` |
| `POST` | `/api/sessions` | începe o sesiune | `201` + sesiunea |
| `GET` | `/api/sessions` | toate sesiunile, cele mai noi primele | `200` |
| `GET` | `/api/sessions/{id}` | o sesiune | `200` / `404` |
| `PATCH` | `/api/sessions/{id}/end` | închide sesiunea | `200` / `404` / `409` dacă e deja închisă |
| `POST` | `/api/sessions/{id}/events` | adaugă perioade de postură (în lot) | `201` / `400` / `404` / `409` |
| `GET` | `/api/sessions/{id}/events` | perioadele unei sesiuni | `200` / `404` |
| `GET` | `/api/stats/daily?date=2027-01-10` | secunde pe fiecare postură + procent de postură greșită | `200` |
| `GET` | `/api/settings` | pragul alertei | `200` |
| `PUT` | `/api/settings` | schimbă pragul (1–600 s) | `200` / `400` |
| `GET` | `/actuator/health` | starea serverului și a bazei de date | `200` |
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
| **8** | 11 teste: unitare (Mockito) și de integrare (MockMvc + H2) | de ce testăm, mock vs. test de integrare | ✅ |
| **9** | `app.py` trimite perioadele la server ([client_api.py](https://github.com/vantohi923/posture-monitor-ml/blob/main/src/client_api.py)) | legătura Python ↔ Java prin HTTP (`requests`) | ✅ |
| **10** | Swagger UI + `Dockerfile` + rulare totul în Docker | OpenAPI, imagini Docker multi-stage | ✅ |
| *urmează* | protecție cu cheie API, apoi JWT | securitate | ⬜ |
| *urmează* | deploy pe AWS (ECR + ECS/App Runner + RDS), GitHub Actions | cloud, CI/CD | ⬜ |

---

## Ce am observat / probleme rezolvate

| Problemă | Cauză | Rezolvare |
|---|---|---|
| `docker compose up` → `failed to connect to the docker API` | Docker Desktop era oprit / WSL blocat (`0x80072746`) | `wsl --shutdown`, apoi repornit Docker Desktop |
| `port is already allocated` pe 5432 | alt proiect folosea deja PostgreSQL pe 5432 | baza acestui proiect pe **5433** |
| `exec format error` la pornirea PostgreSQL | imaginea s-a descărcat corupt când discul C: era plin | eliberat spațiu, folosit `postgres:17-alpine` |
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
| Validation | — | verificarea datelor primite (`@NotNull`, `@Pattern`, `@Positive`) |
| Actuator | — | `/actuator/health`, util la deploy |
| springdoc-openapi | 3.3.0 | Swagger UI |
| JUnit 5, Mockito, MockMvc, H2 | — | teste |
| Docker, Docker Compose | — | baza de date și aplicația în containere |
