# Codul explicat — posture-api

Ce face fiecare clasă, pe înțelesul unui începător, plus ce să spui la interviu.

---

## 1. Drumul unei cereri, de la început la sfârșit

Exemplu: `app.py` trimite „am stat cocoșat 42 de secunde”.

```
POST /api/sessions/5/events   { "events": [ { "posture": "cocosat", "startedAt": "...", "durationSeconds": 42 } ] }
   │
   ▼
PostureEventController.add(5, request)
   │  @RequestBody: JSON → obiect PostureEventsRequest
   │  @Valid: verifică regulile (postura e drept/cocosat/aplecat? durata > 0?)  → dacă nu: 400
   ▼
PostureEventService.addEvents(5, request)
   │  caută sesiunea 5                          → dacă nu există: 404
   │  e închisă?                                → dacă da: 409
   │  transformă fiecare DTO în entitate PostureEvent
   ▼
PostureEventRepository.saveAll(events)
   │  Hibernate scrie: INSERT INTO posture_events (...) VALUES (...)
   ▼
PostgreSQL
   │
   ▼
răspuns 201 Created + lista evenimentelor salvate (JSON)
```

Erorile nu sunt tratate în fiecare controller, ci **într-un singur loc**: `GlobalExceptionHandler`.

---

## 2. Adnotările (cuvintele cu `@`), pe scurt

| Adnotare | Ce înseamnă |
|---|---|
| `@SpringBootApplication` | punctul de pornire: Spring caută singur toate clasele de mai jos |
| `@RestController` | clasa răspunde la cereri web și întoarce JSON |
| `@RequestMapping("/api/sessions")` | prefixul comun al adreselor din clasă |
| `@GetMapping`, `@PostMapping`, `@PutMapping`, `@PatchMapping` | ce metodă HTTP + ce adresă apelează metoda |
| `@PathVariable` | valoarea vine din adresă: `/api/sessions/5` → `id = 5` |
| `@RequestParam` | valoarea vine de după `?`: `?date=2027-01-10` |
| `@RequestBody` | JSON-ul din cerere devine obiect Java |
| `@Valid` | verifică regulile de validare din DTO |
| `@ResponseStatus(HttpStatus.CREATED)` | răspunde cu 201 în loc de 200 |
| `@Service` | clasă cu regulile aplicației; Spring o creează și o „injectează” unde e nevoie |
| `@Transactional` | operațiile din metodă se fac „ori toate, ori niciuna” în baza de date |
| `@Entity`, `@Table` | clasa devine tabel, fiecare obiect devine un rând |
| `@Id`, `@GeneratedValue` | cheia primară; baza de date dă singură numerele 1, 2, 3… |
| `@ManyToOne`, `@JoinColumn` | multe evenimente → o sesiune; coloana `session_id` |
| `@JsonIgnore` | câmpul nu apare în JSON |
| `@NotNull`, `@NotEmpty`, `@Pattern`, `@Positive`, `@Min`, `@Max` | reguli de validare |
| `@RestControllerAdvice`, `@ExceptionHandler` | un loc central care transformă excepțiile în răspunsuri HTTP |

**Injectarea prin constructor** (folosită peste tot):

```java
public SessionController(SessionService sessionService) {
    this.sessionService = sessionService;
}
```

Nu scriu nicăieri `new SessionService(...)`. Spring vede că, pentru a crea controller-ul, are nevoie de un `SessionService`, îl creează (cu repository-ul lui) și i-l dă. Asta e **injectarea dependențelor**. Avantaj: în teste pot da un service sau un repository **fals** (mock).

---

## 3. Fiecare fișier

### `PostureApiApplication.java`
Metoda `main` pornește Spring: serverul web (Tomcat) pe portul 8080, conexiunea la bază și toate clasele cu adnotări.

### `model/` — entitățile (tabelele)

| Clasă | Tabel | Ce ține |
|---|---|---|
| `Session` | `sessions` | `id`, `startedAt`, `endedAt` (null = încă deschisă); metoda `isEnded()` |
| `PostureEvent` | `posture_events` | `session` (ce sesiune), `posture`, `startedAt`, `durationSeconds` |
| `Settings` | `settings` | un singur rând (`id = 1`): `alertAfterSeconds` (implicit 3) |

- Constructorul gol e cerut de Hibernate (el creează obiectele când citește din bază).
- `ddl-auto=update` din `application.properties` face ca Hibernate să **creeze singur tabelele** după aceste clase.
- `@JsonIgnore` pe `session` din `PostureEvent`: altfel, fiecare eveniment din JSON ar conține toată sesiunea.

### `repository/` — accesul la bază

```java
public interface SessionRepository extends JpaRepository<Session, Long> {
    List<Session> findAllByOrderByStartedAtDesc();
}
```

- E doar o **interfață**. Spring scrie singur implementarea.
- `JpaRepository` dă gata făcute: `save`, `saveAll`, `findById`, `findAll`, `deleteById`.
- **Metode după nume:** Spring citește numele și construiește SQL-ul:

| Nume metodă | SQL generat |
|---|---|
| `findAllByOrderByStartedAtDesc()` | `SELECT * FROM sessions ORDER BY started_at DESC` |
| `findBySessionIdOrderByStartedAt(id)` | `... WHERE session_id = ? ORDER BY started_at` |
| `findByStartedAtGreaterThanEqualAndStartedAtLessThan(from, to)` | `... WHERE started_at >= ? AND started_at < ?` |

### `dto/` — forma datelor din cereri și răspunsuri

**DTO** = Data Transfer Object. Separ „ce primesc de la client” de „ce salvez în bază”. Clientul nu poate trimite, de exemplu, un `id`, pentru că DTO-ul nu are câmpul ăsta.

```java
public record PostureEventRequest(
        @NotNull @Pattern(regexp = "drept|cocosat|aplecat") String posture,
        @NotNull LocalDateTime startedAt,
        @Positive int durationSeconds) { }
```

`record` = clasă scurtă doar cu date: Java scrie singur constructorul, getterii (`posture()`), `equals`, `toString`.

| DTO | Folosit la |
|---|---|
| `PostureEventRequest` | un eveniment primit |
| `PostureEventsRequest` | lotul: `{ "events": [ ... ] }`; `List<@Valid ...>` verifică fiecare element |
| `DailyStatsResponse` | răspunsul de la statistici |
| `SettingsRequest` | `{ "alertAfterSeconds": 5 }`, între 1 și 600 |

### `service/` — regulile aplicației

| Clasă | Metode | Reguli |
|---|---|---|
| `SessionService` | `startSession`, `getAllSessions`, `getSession`, `endSession` | sesiune inexistentă → `NotFoundException`; închisă de două ori → `SessionEndedException` |
| `PostureEventService` | `addEvents`, `getEvents` | nu adaug evenimente într-o sesiune închisă |
| `StatsService` | `getDailyStats(date)` | adun secundele pe postură cu un `for`; procent = (total − drept) / total; fără împărțire la 0 |
| `SettingsService` | `getSettings`, `updateSettings` | dacă rândul nu există, îl creez cu 3 secunde |

`findById` întoarce un `Optional` („poate e, poate nu e”):

```java
return sessionRepository.findById(id)
        .orElseThrow(() -> new NotFoundException("Sesiunea " + id + " nu exista"));
```

= „dă-mi sesiunea, iar dacă nu e, aruncă excepția mea”.

**Statisticile pe o zi**, cu un exemplu numeric:

```
evenimente: drept 50 s, cocosat 30 s, drept 10 s, aplecat 10 s
drept = 60, cocosat = 30, aplecat = 10, total = 100
postură greșită = (100 − 60) / 100 = 40.0 %
```

### `controller/` — adresele

Controller-ele sunt **subțiri**: primesc cererea, cheamă service-ul, întorc rezultatul. Nicio regulă de business aici.

| Controller | Adrese |
|---|---|
| `PingController` | `GET /api/ping` |
| `SessionController` | `POST/GET /api/sessions`, `GET /api/sessions/{id}`, `PATCH /api/sessions/{id}/end` |
| `PostureEventController` | `POST/GET /api/sessions/{sessionId}/events` |
| `StatsController` | `GET /api/stats/daily?date=...` (fără dată → azi) |
| `SettingsController` | `GET/PUT /api/settings` |

**De ce aceste metode HTTP:**

| Metodă | Când |
|---|---|
| `GET` | citesc, nu schimb nimic |
| `POST` | creez ceva nou (sesiune, evenimente) → 201 |
| `PUT` | înlocuiesc o valoare întreagă (setările) |
| `PATCH` | modific doar o parte (închid sesiunea = setez doar `endedAt`) |

### `exception/` — erorile

| Clasă | Când | Cod HTTP |
|---|---|---|
| `NotFoundException` | sesiunea nu există | **404** Not Found |
| `SessionEndedException` | sesiunea e deja închisă | **409** Conflict |
| validare eșuată (`MethodArgumentNotValidException`) | postură greșită, durată 0 | **400** Bad Request |
| JSON stricat (`HttpMessageNotReadableException`) | | **400** |
| parametru greșit (`MethodArgumentTypeMismatchException`) | `/api/sessions/abc` | **400** |

`GlobalExceptionHandler` le prinde pe toate și răspunde mereu la fel: `{ "error": "mesaj" }`. Fără el, clientul ar primi un 500 greu de înțeles.

### `application.properties`

```properties
spring.datasource.url=${DB_URL:jdbc:postgresql://localhost:5433/posture}
```

`${DB_URL:...}` = „citește variabila de mediu `DB_URL`; dacă nu există, folosește valoarea de după `:`”. Așa același cod rulează local (5433), în Docker (`postgres:5432`) și pe AWS, **fără să schimb codul**. Pe AWS, parola va veni din AWS Secrets Manager, nu din fișier.

---

## 4. Testele

| Test | Tip | Ce verifică |
|---|---|---|
| `SessionServiceTest` | **unitar** (Mockito) | sesiunea nouă are oră de start; id inexistent → excepție; închidere dublă → excepție și **nu** salvează |
| `StatsServiceTest` | **unitar** (Mockito) | suma pe posturi și procentul (40.0%); zi fără date → zerouri, fără împărțire la 0 |
| `ApiIntegrationTest` | **integrare** (MockMvc + H2) | fluxul complet: sesiune → evenimente → statistici → închidere → 409; postură invalidă → 400; sesiune inexistentă → 404; setări 3 → 5 → 0 respins |
| `PostureApiApplicationTests` | integrare | aplicația pornește |

**Unitar vs. integrare:**
- **unitar**: testez **o clasă** singură; dependențele sunt „mock-uri” (dubluri false) cărora le spun ce să răspundă. Foarte rapid.
- **integrare**: pornesc **toată aplicația** și trimit cereri HTTP de probă. Prinde greșeli între straturi (JSON, validare, SQL).

În teste baza de date e **H2 în memorie** (`src/test/resources/application.properties`), deci `.\mvnw test` merge și fără Docker. Compromis: H2 nu e 100% identic cu PostgreSQL. Pasul următor ar fi **Testcontainers** (PostgreSQL real, pornit automat în teste).

---

## 5. Docker

**`docker-compose.yml`**
- `postgres`: baza de date, portul **5433** pe Windows; datele stau în volumul `posture-data` și rămân după oprire.
- `api` (profilul `app`): serverul Java în container. În rețeaua Docker, baza se numește `postgres`, de aceea `DB_URL=jdbc:postgresql://postgres:5432/posture`.

**`Dockerfile` (multi-stage)**
1. etapa `build`: imagine cu **JDK** complet → descarc dependențele → compilez → `app.jar`;
2. etapa finală: imagine doar cu **JRE** (mai mică) + `app.jar` → `java -jar app.jar`.

Copiez întâi `pom.xml` și abia apoi `src`: dacă schimb doar codul, Docker refolosește stratul cu dependențele deja descărcate, iar build-ul e mult mai rapid.

---

## 6. Legătura cu Python (`ProiectML/src/client_api.py`)

| Moment în `app.py` | Ce face clientul |
|---|---|
| pornire | `POST /api/sessions` → ține minte id-ul; `GET /api/settings` → pragul alertei |
| se schimbă postura | trimite perioada încheiată: `POST /api/sessions/{id}/events` |
| ieșire (`q`) | trimite ultima perioadă și `PATCH /api/sessions/{id}/end` |

- timeout de **1 secundă**, ca să nu blocheze camera;
- serverul oprit → mesaj în consolă, aplicația merge normal;
- dacă o cerere nu ajunge, evenimentul rămâne în `neprimite` și se retrimite la următoarea schimbare;
- perioadele sub 1 secundă (pâlpâiri ale predicției) sunt ignorate.

---

## 7. Întrebări de interviu și răspunsuri scurte

| Întrebare | Răspuns |
|---|---|
| De ce 3 straturi? | fiecare are o singură treabă: controller = HTTP, service = reguli, repository = bază; se testează și se schimbă separat |
| De ce DTO și nu entitatea direct în `@RequestBody`? | controlez exact ce poate trimite clientul (nu poate seta `id`) și pun validarea acolo |
| Ce face `@Transactional`? | dacă ceva eșuează la mijloc, nu rămân date pe jumătate salvate |
| Ce e injectarea dependențelor? | Spring creează obiectele și le dă prin constructor; în teste pot da mock-uri |
| 400 vs 404 vs 409? | 400 = date greșite; 404 = nu există; 409 = cererea e corectă, dar intră în conflict cu starea (sesiune închisă) |
| De ce PATCH la închidere? | modific doar un câmp (`endedAt`), nu toată sesiunea |
| De ce trimiți perioade și nu fiecare cadru? | 30 de cadre/s ar însemna mii de cereri inutile; o perioadă la schimbarea posturii e suficientă pentru statistici |
| De ce nu trimiți imagini? | confidențialitate (GDPR): pe server ajung doar postura și durata |
| De ce H2 în teste? | teste rapide, fără Docker; compromisul e că nu e identic cu PostgreSQL → Testcontainers ar fi pasul următor |
| Cum ai rula asta în producție? | imaginea Docker în AWS (ECS/App Runner), PostgreSQL în RDS, parola în Secrets Manager prin variabila `DB_PASSWORD` |
| Ce ai îmbunătăți? | autentificare (cheie API → JWT), migrații cu Flyway în loc de `ddl-auto=update`, Testcontainers, paginare la liste |
