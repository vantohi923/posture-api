# posture-api

Server REST în **Java (Spring Boot)** pentru proiectul [posture-monitor-ml](https://github.com/vantohi923/posture-monitor-ml).

Aplicația de pe laptop (Python) recunoaște postura din camera web. Acest server **primește evenimentele** de la ea, le **salvează** și **calculează statistici** (de exemplu: „azi ai stat cocoșat 47 de minute”).

> **Stadiu:** Ziua 0 ✅ — proiectul generat cu Spring Initializr pornește, `/actuator/health` răspunde `{"status":"UP"}`. Urmează Ziua 1 (primul endpoint).

---

## Cum se leagă de proiectul ML

```mermaid
flowchart LR
    A(("app.py<br/>Python")) -- "trimite evenimente<br/>(fără imagini!)" --> B(("posture-api<br/>Java"))
    B -- "salvează" --> C[("PostgreSQL")]
    B -- "pragul alertei" --> A
    D(("dashboard /<br/>browser")) -- "cere statistici" --> B
```

- **Imaginile nu părăsesc niciodată laptopul.** Pe server ajung doar evenimente de forma:
  ```json
  { "postura": "cocosat", "inceput": "2027-01-10T14:32:05", "durataSecunde": 42 }
  ```
- Legătura merge **în ambele sensuri**: Python trimite date, iar Java îi spune după câte secunde să dea alerta.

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

**Denumiri:** clasele, metodele și URL-urile sunt în **engleză** (așa se scrie în firme), iar comentariile și acest README sunt în **română**.

---

## Cele 3 straturi, explicate simplu

```
cerere HTTP (de la Python sau din browser)
   │
   ▼
Controller   → „recepția”: primește cererea, verifică datele, întoarce răspunsul (JSON)
   │
   ▼
Service      → „bucătăria”: regulile aplicației (de ex. nu adaugi evenimente într-o sesiune închisă)
   │
   ▼
Repository   → „depozitul”: citește și scrie în baza de date (Spring scrie singur SQL-ul)
   │
   ▼
PostgreSQL
```

De ce 3 straturi: fiecare clasă are **o singură treabă**, deci e ușor de testat și de schimbat.

---

## Datele pe care le salvăm

```
Session (o sesiune de lucru la birou)
 ├─ id
 ├─ startedAt     când ai pornit app.py
 └─ endedAt       când l-ai oprit (gol cât timp rulează)

PostureEvent (o perioadă în aceeași postură)
 ├─ id
 ├─ session       din ce sesiune face parte   (multe evenimente → o sesiune)
 ├─ posture       "drept" / "cocosat" / "aplecat"
 ├─ startedAt
 └─ durationSeconds

Settings (o singură linie)
 └─ alertAfterSeconds   după câte secunde de postură greșită apare alerta (acum 3)
```

---

## Endpoint-urile (ce va ști serverul)

| Metodă | URL | Ce face |
|---|---|---|
| `GET` | `/api/ping` | test: răspunde `"pong"` |
| `POST` | `/api/sessions` | începe o sesiune nouă |
| `GET` | `/api/sessions` | lista sesiunilor |
| `PATCH` | `/api/sessions/{id}/end` | închide o sesiune |
| `POST` | `/api/sessions/{id}/events` | adaugă evenimente de postură |
| `GET` | `/api/stats/daily?date=2027-01-10` | câte secunde din fiecare postură într-o zi |
| `GET` / `PUT` | `/api/settings` | citește / schimbă pragul alertei |
| `GET` | `/actuator/health` | „serverul e în viață?” (gata, vine cu Spring) |

---

## Planul pe zile

Fiecare zi = o bucată mică, scrisă de mine pas cu pas, testată, apoi commit.

| Zi | Ce fac | Ce învăț | Stadiu |
|---|---|---|---|
| **0** | generez proiectul, îl pornesc, verific `/actuator/health` | structura unui proiect Spring Boot, Maven Wrapper | ✅ |
| **1** | primul controller: `GET /api/ping` | `@RestController`, `@GetMapping`, ce e un endpoint | ⬜ |
| **2** | PostgreSQL în Docker (`docker-compose.yml`) + conectare | Docker, `application.properties`, JPA | ⬜ |
| **3** | entitatea `Session` + repository + service + controller | `@Entity`, `JpaRepository`, cele 3 straturi | ⬜ |
| **4** | `PostureEvent`: adaug evenimente într-o sesiune | relația `@ManyToOne`, DTO cu `record`, `@Valid` | ⬜ |
| **5** | erori frumoase: 404 dacă sesiunea nu există, 400 dacă datele sunt greșite | excepții, `@RestControllerAdvice`, coduri HTTP | ⬜ |
| **6** | statistici pe zi: secunde pe fiecare postură | interogări în repository, agregare simplă | ⬜ |
| **7** | `Settings`: pragul alertei citit de app.py | `GET` + `PUT`, o singură linie în tabel | ⬜ |
| **8** | teste: service (JUnit + Mockito) și controller (MockMvc) | de ce testăm, cum arată un test | ⬜ |
| **9** | `app.py` trimite evenimente la server | legătura Python ↔ Java prin HTTP (`requests`) | ⬜ |
| **10** | documentație Swagger + aplicația în Docker + README final | OpenAPI, `Dockerfile` | ⬜ |
| *mai târziu* | protecție cu cheie API, apoi JWT; deploy pe AWS | securitate, cloud | ⬜ |

---

## Cum arată codul (exemple de nivelul țintă)

**Controller** — doar primește și răspunde:

```java
@RestController
@RequestMapping("/api/sessions")
public class SessionController {

    private final SessionService sessionService;

    // Spring îmi dă singur SessionService-ul (injectare prin constructor)
    public SessionController(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @PostMapping
    public Session start() {
        return sessionService.startSession();
    }
}
```

**Service** — regula aplicației, scrisă clar:

```java
@Service
public class SessionService {

    private final SessionRepository sessionRepository;

    public SessionService(SessionRepository sessionRepository) {
        this.sessionRepository = sessionRepository;
    }

    public Session startSession() {
        Session session = new Session();
        session.setStartedAt(LocalDateTime.now());
        return sessionRepository.save(session);
    }
}
```

**Repository** — o interfață, fără cod: Spring scrie singur SQL-ul:

```java
public interface SessionRepository extends JpaRepository<Session, Long> {
}
```

**DTO** — datele care vin de la Python, cu validare:

```java
public record PostureEventRequest(
        @NotBlank String posture,
        @NotNull LocalDateTime startedAt,
        @Positive int durationSeconds
) {
}
```

---

## Rulare

Cerințe: **Java 17+** (Maven nu trebuie instalat, vine `mvnw` în proiect); din Ziua 2 și **Docker**.

```powershell
cd E:\An3\posture-api
.\mvnw spring-boot:run
```

Apoi în browser: <http://localhost:8080/actuator/health> → `{"status":"UP"}`.

Oprire: `Ctrl + C` în terminal.

---

## Tehnologii

| Ce | Versiune | Pentru ce |
|---|---|---|
| Java | 17 | limbajul |
| Spring Boot | 4.2.1 | framework-ul pentru server |
| Spring Web MVC | — | endpoint-uri REST |
| Validation | — | verificarea datelor primite (`@NotBlank`, `@Positive`) |
| Actuator | — | `/actuator/health`, util la deploy |
| *de adăugat:* Spring Data JPA + PostgreSQL | — | baza de date (Ziua 2) |
| *de adăugat:* JUnit 5, Mockito | — | teste (Ziua 8) |
