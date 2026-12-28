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
- Până în Ziua 10, `ddl-auto=update` făcea ca Hibernate să **creeze singur tabelele** după aceste clase. Din Ziua 11 tabelele le scriu eu în SQL (Flyway, vezi secțiunea 8), iar Hibernate doar verifică (`validate`).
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
| Ce ai îmbunătăți? | autentificare (cheie API → JWT), Testcontainers (teste pe PostgreSQL adevărat), paginare la liste |

---

## 8. Baza de date (Zilele 11–14)

Ce am făcut, pe scurt: **schema bazei o scriu eu în SQL**, statisticile le calculează **baza de date**, am un **view**, o **tranzacție** și un fișier cu interogări de exersat. Stilul e cel din laboratoarele de Baze de date: constrângeri cu nume, `JOIN`, `GROUP BY`, subinterogări. Diferența e că aici e PostgreSQL, nu Oracle.

### Ziua 11 — Flyway: tabelele în fișiere `.sql`

**Problema cu `ddl-auto=update`:** Hibernate modifica singur tabelele la pornire. E comod, dar:
- nu știi exact ce SQL a rulat;
- nu șterge și nu redenumește coloane, deci schema „se strică” în timp;
- într-o firmă, schimbările bazei trebuie să fie în Git, revizuite, la fel pe toate calculatoarele.

**Soluția: migrări.** Fiecare schimbare a bazei e un fișier numerotat:

```
src/main/resources/db/migration/
  V1__creare_tabele.sql            ← CREATE TABLE sessions, posture_events, settings
  V2__constrangeri_si_indecsi.sql  ← ALTER TABLE ... ADD CONSTRAINT ... CHECK, CREATE INDEX
  V3__view_rezumat_sesiuni.sql     ← CREATE VIEW session_summary
```

La pornire, Flyway:
1. se uită în tabela `flyway_schema_history` ce versiuni au rulat deja;
2. rulează **doar** fișierele noi, în ordine;
3. le notează. Un fișier deja rulat **nu se mai modifică niciodată**; o schimbare nouă = `V4__...sql`.

Apoi Hibernate doar **verifică** (`ddl-auto=validate`): dacă o clasă `@Entity` nu se potrivește cu tabela, aplicația nu pornește. Mai bine o eroare la pornire decât date greșite.

**Constrângeri cu nume**, ca în Laboratorul 4 (`tabela_coloana_tip`):

```sql
CONSTRAINT posture_events_session_id_fk FOREIGN KEY (session_id) REFERENCES sessions (id)
CONSTRAINT posture_events_posture_ck CHECK (posture IN ('drept', 'cocosat', 'aplecat'))
CONSTRAINT settings_alert_ck CHECK (alert_after_seconds BETWEEN 1 AND 600)
```

De ce le pun **și în bază**, nu doar în Java (`@Pattern`, `@Min`)? Java verifică doar cererile care trec prin API. Baza verifică **orice** scriere, inclusiv din `psql`, din alt program sau după un bug. Testul `checkConstraints_rejectBadDataWrittenDirectlyInDatabase` scrie direct în bază, ocolind Java, și verifică că baza refuză.

**Indecși:**

```sql
CREATE INDEX posture_events_started_at_idx ON posture_events (started_at);
CREATE INDEX posture_events_session_id_idx ON posture_events (session_id);
```

Un index e ca indexul de la sfârșitul unei cărți: în loc să citească toate rândurile, baza sare direct la cele cerute. Costul: ocupă spațiu și face `INSERT`-urile puțin mai lente (și indexul trebuie actualizat). Îi pun pe coloanele după care **caut des**: data, la statistici, și sesiunea, la detalii. PostgreSQL face singur index pentru `PRIMARY KEY` și `UNIQUE`, dar **nu** pentru `FOREIGN KEY`.

**Baza veche.** Baza ta exista deja, creată de Hibernate și cu date în ea. `spring.flyway.baseline-on-migrate=true` + `baseline-version=1` îi spune lui Flyway: „tabelele de la V1 există deja, începe cu V2”. Datele au rămas, iar înainte am făcut o copie cu `pg_dump`. Singura diferență: în baza veche, cheia străină are numele dat de Hibernate (`fkalsvih...`), iar într-o bază nouă are numele din V1.

### Ziua 12 — statisticile în SQL

Înainte: Java încărca **toate** perioadele zilei și le aduna cu un `for`. Acum baza face adunarea și trimite doar câteva rânduri:

```sql
SELECT CAST(e.started_at AS DATE) AS stat_day,
       e.posture                  AS posture,
       SUM(e.duration_seconds)    AS seconds
FROM posture_events e
WHERE e.started_at >= :from AND e.started_at < :to
GROUP BY CAST(e.started_at AS DATE), e.posture
ORDER BY stat_day, posture
```

Exemplu: 1000 de perioade într-o săptămână → baza întoarce cel mult 7 zile × 3 posturi = **21 de rânduri**.

| Bucată | Ce face |
|---|---|
| `@Query(value = """...""", nativeQuery = true)` | SQL scris de mine, rulat exact așa (nu JPQL, nu generat din numele metodei) |
| `:from`, `:to` + `@Param` | parametri; valorile **nu se lipesc** în text, deci SQL injection nu e posibil |
| `>= :from AND < :to` | ziua întreagă: de la 00:00 inclusiv până la 00:00 de a doua zi exclusiv |
| `List<Object[]>` | fiecare rând e un vector: `[ziua, postura, secunde]` |
| `((Number) row[2]).intValue()` | `SUM` întoarce un număr mare (`Long`), îl transform în `int` |

Java mai face doar ce nu e treabă de SQL: zilele fără date apar cu 0, plus procentul și forma JSON-ului. `/api/stats/daily` folosește aceeași metodă, cu o singură zi.

**Endpoint nou:** `GET /api/stats/days?from=...&to=...`. Dashboard-ul poate cere 7 zile cu **o** cerere, în loc de 7. Regula: cel mult 31 de zile, iar `from` trebuie să fie înainte de `to`; altfel `400` cu `BadRequestException`.

### Ziua 13 — VIEW, LEFT JOIN și tranzacție

**View** = o interogare salvată în bază, pe care o citești ca pe o tabelă:

```sql
CREATE VIEW session_summary AS
SELECT s.id, s.started_at, s.ended_at,
       COUNT(e.id)                          AS event_count,
       COALESCE(SUM(e.duration_seconds), 0) AS total_seconds,
       COALESCE(SUM(CASE WHEN e.posture <> 'drept' THEN e.duration_seconds ELSE 0 END), 0) AS bad_seconds
FROM sessions s
LEFT JOIN posture_events e ON e.session_id = s.id
GROUP BY s.id, s.started_at, s.ended_at;
```

- **`LEFT JOIN`**, nu `JOIN`: păstrează și sesiunile **fără** perioade. Cu `JOIN` simplu ar dispărea din rezultat.
- **`COUNT(e.id)`**, nu `COUNT(*)`: la o sesiune goală, `e.id` e `NULL` și nu se numără, deci dă 0. `COUNT(*)` ar da 1.
- **`COALESCE(..., 0)`**: `SUM` pe nimic dă `NULL`; vreau 0 (e `NVL` din Oracle).
- În Java: `SessionSummary` e un `@Entity` cu **`@Immutable`** (doar citire) pe `session_summary`, iar `GET /api/sessions/summary` îl întoarce.

**Tranzacție** = mai multe comenzi care se fac **ori toate, ori niciuna**:

```java
@Transactional
public void deleteSession(Long id) {
    Session session = getSession(id);                // 404 dacă nu există
    postureEventRepository.deleteBySessionId(id);    // DELETE FROM posture_events WHERE session_id = ?
    sessionRepository.delete(session);               // DELETE FROM sessions WHERE id = ?
}
```

- Ordinea: **întâi copiii, apoi părintele**. Altfel cheia străină refuză ștergerea sesiunii.
- Dacă a doua comandă dă eroare, Spring face **ROLLBACK** și perioadele nu rămân șterse pe jumătate. Dacă totul merge, face **COMMIT**.
- `@Modifying` pe `deleteBySessionId`: anunță că interogarea **schimbă** date. Un singur `DELETE` pentru toate perioadele, nu câte unul pentru fiecare.
- Alternativa: `ON DELETE CASCADE` pe cheia străină, adică baza șterge singură copiii. Am ales varianta explicită ca să se vadă tranzacția.

### Ziua 14 — `sql/interogari.sql` și testele

[sql/interogari.sql](sql/interogari.sql) are **23 de interogări** pe datele proiectului, în ordinea laboratoarelor:

| Laborator | Ce găsești |
|---|---|
| 5 | `WHERE`, `ORDER BY`, `BETWEEN`, `IN`, `IS NULL` |
| 6 | `TO_CHAR`, `ROUND`, `COALESCE`, `CASE`, diferența dintre două date |
| 7 | `INNER JOIN`, `LEFT JOIN` + `IS NULL` (sesiuni fără date), **self-join** (perioada următoare) |
| 8 | `COUNT`, `SUM`, `AVG`, `MAX`, `GROUP BY`, `HAVING` |
| 9–10 | subinterogări single-row, `IN`, **corelate**, `EXISTS`, `WITH`, subinterogare în `FROM` |
| 11–12 | `EXCEPT` (= `MINUS`), `INTERSECT`, `BEGIN` / `SAVEPOINT` / `ROLLBACK` |
| 4 | dicționarul de date (`information_schema` = `user_constraints`), `EXPLAIN` |

Tranzacția din fișier se termină cu `ROLLBACK`, deci poți rula tot fișierul fără să schimbi datele. Deschizi baza cu `docker exec -it posture-db psql -U posture -d posture` și copiezi câte o interogare.

**Testele noi (`DatabaseTest`, 6 teste + 2 noi în `StatsServiceTest` = 20 în total):**
- migrările V1–V3 au rulat și rândul de setări există;
- baza refuză postura greșită, durata negativă, sesiunea inexistentă (FK) și pragul 0;
- `/api/stats/days` adună corect pe zile și include zilele goale;
- view-ul numără corect și păstrează sesiunile goale (`LEFT JOIN`);
- `DELETE` șterge sesiunea **și** perioadele ei.

Testele rulează pe H2 în modul PostgreSQL (`MODE=PostgreSQL`), cu **aceleași** fișiere Flyway, deci testele verifică și SQL-ul. Am verificat totul și pe PostgreSQL-ul real din Docker.

### Întrebări de interviu — baze de date

| Întrebare | Răspuns scurt |
|---|---|
| PRIMARY KEY vs FOREIGN KEY? | PK identifică unic un rând (unic + NOT NULL); FK leagă un rând de PK-ul altei tabele, iar baza nu te lasă să pui o valoare care nu există acolo |
| `INNER JOIN` vs `LEFT JOIN`? | INNER: doar rândurile care au pereche în ambele tabele; LEFT: toate din stânga, cu NULL unde nu au pereche (la mine: sesiunile fără perioade) |
| `WHERE` vs `HAVING`? | WHERE filtrează rândurile **înainte** de `GROUP BY`; HAVING filtrează grupurile **după** (poate folosi `SUM`, `COUNT`) |
| `COUNT(*)` vs `COUNT(coloana)`? | `COUNT(*)` numără rândurile; `COUNT(coloana)` sare peste NULL-uri |
| Ce e un index? Când NU îl pui? | o structură care găsește rapid rândurile după o coloană; nu pe tabele mici sau pe coloane rar căutate, pentru că încetinește scrierile |
| Ce e o tranzacție? ACID? | un grup de comenzi „tot sau nimic”. **A**tomicitate (tot sau nimic), **C**onsistență (respectă constrângerile), **I**zolare (tranzacțiile nu se încurcă), **D**urabilitate (după COMMIT rămâne salvat) |
| Ce e un view? | o interogare salvată, folosită ca o tabelă; nu ține date, le calculează la fiecare citire |
| Subinterogare corelată? | folosește o coloană din cererea exterioară și rulează pentru fiecare rând al ei (ex. cea mai lungă perioadă a **fiecărei** sesiuni) |
| `IN` vs `EXISTS`? | `IN` compară cu o listă de valori; `EXISTS` întreabă doar „există măcar un rând?” și se oprește la primul |
| De ce Flyway și nu `ddl-auto=update`? | schema e în Git, versionată, identică peste tot; Hibernate nu ghicește nimic |
| De ce calculezi în SQL și nu în Java? | baza e făcută pentru asta: trimite 21 de rânduri în loc de 1000, mai puțină memorie și rețea |
| Ce e SQL injection și cum îl eviți? | text de la utilizator lipit în SQL care schimbă comanda; îl eviți cu parametri (`:from`, `?`), niciodată cu `"... WHERE x = '" + text + "'"` |
| Ce e problema N+1? | 1 interogare pentru listă + câte 1 pentru fiecare element (ex. perioadele fiecărei sesiuni); o rezolvi cu `JOIN` sau cu un view ca `session_summary` |
| Ce ai folosit la facultate vs în proiect? | la facultate MariaDB și Oracle (SQL*Plus, schema HR); în proiect PostgreSQL. Aceleași concepte, mici diferențe: `NVL` → `COALESCE`, `MINUS` → `EXCEPT`, secvențe → `IDENTITY` |

---

## 9. Linux (Zilele 15–18)

Ce am făcut, pe scurt: **scripturi bash** cu care pornesc, opresc, verific, salvez și analizez sistemul, plus **procese și semnale** aplicate pe serverul real. Stilul e cel din laboratoarele de Sisteme de Operare: `show_help`, validare cu expresii regulate, `[ERROR] ... >&2`, `case`, funcții, `trap`.

Le rulezi în **Git Bash** pe Windows sau în orice terminal Linux. Pe serverul de la AWS vor rula la fel.

### Ziua 15 — `posture.sh`: un script cu subcomenzi

```bash
./scripts/posture.sh status
./scripts/posture.sh logs 100
./scripts/posture.sh export | ./scripts/raport.sh
```

| Bucată din script | Ce face | Laborator |
|---|---|---|
| `#!/bin/bash` (shebang) | prima linie: cu ce program se rulează fișierul | 3 |
| `cd "$(dirname "$0")/.."` | `$0` = calea scriptului; mă mut în folderul proiectului, oriunde aș fi | 3 |
| `$#`, `$1`, `shift`, `"$@"` | numărul de argumente, primul argument, scot primul, toate argumentele | 3–4 |
| `case "$command" in start) ... ;; esac` | aleg ce fac după argument (ca `switch`) | 4 |
| `[[ "$lines" =~ ^[0-9]+$ ]]` | validez cu o expresie regulată | 2, 4 |
| `echo "[ERROR] ..." >&2` | erorile merg pe **stderr**, datele pe **stdout**; așa `export > fisier.csv` nu conține mesaje de eroare | 2 |
| `exit 1` / `exit 0` | **cod de ieșire**: 0 = succes, altceva = eroare. Alte scripturi (sau `cron`, `&&`) se bazează pe el | 3 |
| `command -v docker > /dev/null 2>&1` | verific că o comandă există; arunc tot ce afișează (`/dev/null`) | 2 |
| `while ! is_api_up; do sleep 2; done` | buclă de așteptare, cu limită de timp | 4 |
| `docker top posture-api` | procesele din container (ca `ps`) | 7 |

### Ziua 16 — backup, restaurare, `cron`

```bash
./scripts/backup.sh -k 7                     # păstrez ultimele 7 copii
./scripts/restore.sh backups/posture_....sql.gz   # le verific într-o bază separată
```

- **`getopts "d:k:h"`**: opțiunile de tip `-k 7`. Litera urmată de `:` primește o valoare (`$OPTARG`).
- **Pipe:** `pg_dump | gzip > fisier.sql.gz`. Ieșirea lui `pg_dump` devine intrarea lui `gzip`, fără fișier intermediar.
- **`set -o pipefail`:** fără el, codul de ieșire al unui pipe e doar al **ultimei** comenzi (`gzip`, care reușește mereu). Cu el, dacă `pg_dump` eșuează, aflu.
- **`[ -s fisier ]`** (există și nu e gol) și **`gzip -t`** (arhiva nu e coruptă): verific copia înainte să spun „OK”.
- **Permisiuni:** `chmod 700 backups/` (`rwx------`) și `chmod 600 copie` (`rw-------`). Copiile conțin datele mele, deci doar proprietarul le poate citi. Pe Windows/NTFS nu se vede efectul, pe Linux da.
- **Rotire:** `ls -1t | tail -n +8` = toate copiile în afară de cele mai noi 7, care apoi se șterg.
- **`tee -a backup.log`:** scrie mesajul și pe ecran, și la finalul fișierului de log.
- **`restore.sh`:** implicit refac copia într-o bază **nouă** (`posture_restore`), ca să verific datele fără risc. Pentru baza reală cer să scrii `DA` (`read -r -p`). Numele bazei e validat cu regex, pentru că ajunge în SQL.

**`cron`** = programul Linux care rulează comenzi la ore fixe. Linia din `crontab -e`:

```
0 3 * * *  /home/posture/posture-api/scripts/backup.sh >> /home/posture/backup-cron.log 2>&1
│ │ │ │ │
│ │ │ │ └─ zi din săptămână (0-7, * = oricare)
│ │ │ └─── lună
│ │ └───── zi din lună
│ └─────── ora (3)
└───────── minutul (0)         -> în fiecare noapte la 03:00
```

`2>&1` = și erorile (stderr) merg în același fișier ca restul (stdout).

### Ziua 17 — `raport.sh`: procesare de text

Scriptul e un **filtru**: citește de la stdin sau dintr-un fișier și scrie la stdout, ca `grep` sau `sort`. De aceea merge în pipe:

```bash
./scripts/posture.sh export | ./scripts/raport.sh -z 2026-12-22
```

| Comandă | Ce face în raport |
|---|---|
| `tail -n +2` | sare peste antetul CSV |
| `grep -E '^[0-9]+,(drept\|cocosat\|aplecat),...$'` | păstrează doar liniile valide (regex extins) |
| `grep -F ",2026-12-22"` | doar ziua cerută (`-F` = text fix, nu regex) |
| `cut -d, -f1 \| sort -u \| wc -l` | câte sesiuni diferite (coloana 1, valori unice, numărate) |
| `awk -F, '{ sec[$2] += $4 } END { ... }'` | sume pe fiecare postură (tablouri asociative, `END` după ultima linie) |
| `sort -t, -k4,4nr \| head -n 3` | top 3 după coloana 4, numeric, descrescător |
| `sort \| uniq -c \| sort -nr` | numără aparițiile fiecărei perechi, cele mai dese primele |
| `mktemp` + `trap 'rm -f "$tmp"' EXIT` | fișier temporar cu nume unic, șters automat la ieșire |

### Ziua 18 — procese, semnale, utilizatori

**Semnale** (lab. 8). Un semnal e o „întrerupere software” trimisă unui proces:

| Semnal | Nr. | Cine îl trimite | Poate fi prins? |
|---|---|---|---|
| `SIGINT` | 2 | `Ctrl + C` | da |
| `SIGTERM` | 15 | `kill PID`, `docker stop`, `systemctl stop` | da: „te rog, oprește-te” |
| `SIGKILL` | 9 | `kill -9 PID`, Docker după `stop_grace_period` | **nu**: nucleul oprește procesul pe loc |

**`monitor.sh` prinde semnalele cu `trap`:**

```bash
trap 'on_signal SIGINT' INT
trap 'on_signal SIGTERM' TERM
...
sleep "$interval" &      # sleep în fundal; $! = PID-ul lui
sleep_pid=$!
wait "$sleep_pid"        # wait poate fi întrerupt imediat de semnal
```

Testat: `./scripts/monitor.sh &`, apoi `kill -TERM <PID>`. Scriptul afișează „am primit semnalul SIGTERM”, rezumatul (verificări, eșecuri) și iese cu codul 0. Cu `kill -9` s-ar opri fără rezumat. `$$` = PID-ul scriptului.

**Serverul Java la `SIGTERM`** (`server.shutdown=graceful`):

```
docker stop posture-api
  -> Docker trimite SIGTERM procesului cu PID 1 din container (java)
  -> Spring: „Commencing graceful shutdown” (nu mai primește cereri noi, le termină pe cele începute)
  -> închide conexiunile la PostgreSQL („HikariPool-1 - Shutdown completed”)
  -> procesul iese cu codul 143 = 128 + 15 (15 = SIGTERM)
dacă nu se oprește în 30 s (stop_grace_period) -> SIGKILL, cod 137 = 128 + 9
```

Testat: s-a oprit curat în 0,6 s, cu codul 143. În `Dockerfile`, `ENTRYPOINT ["java", "-jar", "app.jar"]` (forma cu paranteze) face ca **java să fie PID 1** și să primească semnalul direct. Cu forma `ENTRYPOINT java -jar app.jar`, semnalul ar ajunge la `/bin/sh`, nu la java.

**Utilizatori și permisiuni:**

```dockerfile
RUN groupadd --system posture && useradd --system --gid posture --no-create-home posture
COPY --from=build --chown=posture:posture /app/target/*.jar app.jar
RUN chmod 440 app.jar      # r--r----- : proprietarul și grupul citesc, nimeni nu scrie
USER posture
```

Testat: în container, `id` → `uid=999(posture)`, iar `touch /etc/x` → `Permission denied`. Dacă cineva ar găsi o breșă în aplicație, ar avea drepturile utilizatorului `posture`, nu pe ale lui root.

**Alte lucruri mici, dar întrebate:**
- **`healthcheck` cu `pg_isready`** + `depends_on: condition: service_healthy`: serverul pornește abia când baza **primește conexiuni**, nu doar când containerul a pornit.
- **`.gitattributes` cu `*.sh text eol=lf`:** pe Windows liniile se termină cu `\r\n` (CRLF), pe Linux cu `\n` (LF). Un script cu CRLF dă pe Linux eroarea `/bin/bash^M: bad interpreter`.
- **`chmod +x`** (bitul de execuție) e salvat și în Git (`100755`), ca `./scripts/posture.sh` să meargă direct după `git clone`.
- **ShellCheck:** verifică automat scripturile bash (ghilimele uitate, variabile nefolosite...). Toate scripturile trec, cu o excepție explicată în comentariu.

### Comenzi Linux de știut pentru interviu

| Ce vrei | Comanda |
|---|---|
| unde sunt, ce fișiere am (cu permisiuni) | `pwd`, `ls -la` |
| caut un fișier / un text în fișiere | `find . -name "*.log"`, `grep -rn "ERROR" logs/` |
| urmăresc un log în timp real | `tail -f app.log` |
| procesele mele / unul anume | `ps aux`, `ps aux \| grep java`, `pgrep java` |
| ce consumă CPU și memorie | `top` (sau `htop`), `free -h` |
| spațiu pe disc / cât ocupă un folder | `df -h`, `du -sh backups/` |
| cine ascultă pe portul 8080 | `ss -ltnp \| grep 8080` (sau `lsof -i :8080`) |
| opresc un proces | `kill PID` (SIGTERM), `kill -9 PID` (SIGKILL, doar la nevoie) |
| rulez în fundal / după ce ies din SSH | `comanda &`, `jobs`, `nohup comanda &` |
| permisiuni și proprietar | `chmod 640 f`, `chmod +x s.sh`, `chown posture:posture f` |
| servicii (systemd) | `systemctl status/start/stop/restart posture-api`, `journalctl -u posture-api -f` |
| conectare la server, copiere fișiere | `ssh user@ip`, `scp f user@ip:/cale/` |
| variabile de mediu | `echo $PATH`, `export DB_PASSWORD=...`, `env` |
| testez un endpoint | `curl -s http://localhost:8080/actuator/health` |

### Întrebări de interviu — Linux

| Întrebare | Răspuns scurt |
|---|---|
| Ce înseamnă `chmod 640`? | 3 cifre = proprietar, grup, ceilalți; r=4, w=2, x=1. 6 = rw-, 4 = r--, 0 = ---, deci proprietarul citește și scrie, grupul doar citește, ceilalți nimic |
| `kill` vs `kill -9`? | `kill` trimite SIGTERM: procesul poate face curat (termină cererile, închide conexiunile). `kill -9` = SIGKILL, oprire forțată, nu poate fi prins; doar dacă SIGTERM nu merge |
| Ce e un proces? PID? | un program în execuție; PID = numărul lui unic. Procesul părinte creează copii (`fork`), copilul poate rula alt program (`exec`) |
| Ce e un pipe? | `a \| b`: ieșirea lui `a` devine intrarea lui `b`, fără fișier intermediar (ex. `export \| raport.sh`) |
| stdin, stdout, stderr? | descriptorii 0, 1, 2. `>` redirecționează stdout, `2>` stderr, `2>&1` stderr în același loc cu stdout |
| Ce înseamnă codul de ieșire? | 0 = succes, altceva = eroare; îl vezi cu `echo $?`. 128 + N = oprit de semnalul N (143 = SIGTERM, 137 = SIGKILL) |
| Cum vezi de ce nu pornește un serviciu? | `systemctl status x`, `journalctl -u x`, `docker logs x`, verific portul cu `ss -ltnp`, spațiul cu `df -h` |
| De ce nu rulezi aplicația ca root? | principiul celui mai mic privilegiu: dacă aplicația e compromisă, atacatorul are doar drepturile utilizatorului ei |
| Ce e `cron`? | serviciul care rulează comenzi la ore fixe; `crontab -e`, 5 câmpuri: minut, oră, zi, lună, zi din săptămână |
| Cum ai face backup la o bază? | `pg_dump \| gzip` într-un fișier cu data în nume, verificat (`gzip -t`), păstrez ultimele N, rulat noaptea din `cron`, testat periodic cu restaurare |
| De ce `set -o pipefail`? | ca un pipe să eșueze dacă **orice** comandă din el eșuează, nu doar ultima |
| Ce e `/bin/bash^M: bad interpreter`? | scriptul are terminații de rând Windows (CRLF); se repară cu `dos2unix` sau `.gitattributes` |
| Ce ai făcut la Sisteme de Operare? | bash (lab. 2–5), apeluri sistem pentru fișiere (6), procese `fork`/`exec`/`wait` (7), semnale (8), semafoare (9), pipe-uri și FIFO (10), cozi de mesaje (11), memorie partajată (12). În proiect am aplicat direct partea de bash, procese și semnale |

---

## 10. CI cu GitHub Actions (Zilele 19–20)

### Ce e CI, pe scurt
**CI (Continuous Integration)** = la fiecare `git push`, un server verifică **automat** că proiectul încă merge: compilează, rulează testele, construiește imaginea. Dacă ceva pică, aflu imediat, nu după o săptămână.

GitHub Actions e serviciul de CI al GitHub-ului (gratuit pentru repository-uri publice). Totul e descris într-un singur fișier: [.github/workflows/ci.yml](.github/workflows/ci.yml).

> **CI vs CD:** CI = *verific* codul automat. CD (Continuous Delivery/Deployment) = *livrez* automat (public imaginea, pun aplicația pe server). Zilele 19–20 sunt CI; Ziua 21 începe partea de CD.

### Cum arată pipeline-ul

```mermaid
flowchart LR
    P["git push"] --> T["teste<br/>mvnw verify"]
    P --> S["scripturi<br/>bash -n + ShellCheck"]
    T -- "needs: teste" --> D["docker<br/>build + verific non-root"]
```

- **teste** și **scripturi** rulează **în paralel**, pe mașini Ubuntu separate.
- **docker** pornește doar dacă **teste** a trecut (`needs: teste`): nu are sens să construiesc o imagine din cod stricat.

### Cuvintele din fișierul YAML

| Cuvânt | Ce înseamnă |
|---|---|
| `on:` | **când** rulează: `push` pe `main`, `pull_request`, `workflow_dispatch` (buton manual) |
| `jobs:` | grupurile de pași; fiecare job are **mașina lui**, curată |
| `runs-on: ubuntu-latest` | pe ce sistem rulează (Linux) |
| `steps:` | pașii, în ordine; dacă unul pică, restul se opresc |
| `uses:` | folosesc o **acțiune** gata făcută (ex. `actions/setup-java@v5` instalează Java) |
| `run:` | rulez o **comandă** de shell, exact ca în terminal |
| `with:` | parametrii unei acțiuni (ex. `java-version: '17'`) |
| `needs:` | jobul așteaptă alt job și pornește doar dacă acela a trecut |
| `if: failure()` | pasul rulează doar dacă ceva a picat (salvez rapoartele testelor) |
| `permissions: contents: read` | pipeline-ul poate doar **citi** codul: drepturi minime, ca la Docker fără root |
| `concurrency` | două push-uri rapide → rularea veche se anulează, nu irosesc minute |
| `timeout-minutes` | dacă ceva se blochează, jobul se oprește singur |

### De ce merge fără PostgreSQL în CI
Testele folosesc **H2 în memorie** (`src/test/resources/application.properties`), în modul compatibil PostgreSQL. Deci pe mașina de CI ajunge doar Java, fără bază de date. Mai simplu și mai rapid.

### Cache
- `cache: maven` la `setup-java`: dependențele descărcate (folderul `~/.m2`) se păstrează între rulări → a doua rulare e mult mai rapidă.
- `cache-from/cache-to: type=gha` la Docker: straturile imaginii se păstrează; dacă nu s-a schimbat `pom.xml`, pasul `dependency:go-offline` nu se mai repetă.

### Verificarea din Ziua 18, făcută automat
Ultimul pas pornește imaginea și rulează `id -un`. Dacă răspunsul nu e `posture`, pipeline-ul pică. Adică dacă cineva șterge din greșeală `USER posture` din `Dockerfile`, aflu imediat.

### Unde văd rezultatul
- tab-ul **Actions** din repository: fiecare rulare, fiecare pas, cu tot ce a afișat;
- lângă fiecare commit: ✅ sau ❌;
- insigna **CI passing** de sus din README.

### Întrebări de interviu — CI/CD

| Întrebare | Răspuns scurt |
|---|---|
| Ce e CI? | la fiecare push, codul e compilat și testat automat pe un server curat; greșelile se văd imediat, nu la integrare |
| CI vs CD? | CI verifică; CD livrează automat (publicare imagine, deploy). Continuous **Delivery** = gata de lansat cu un click; Continuous **Deployment** = se lansează singur |
| Ce rulează pipeline-ul tău? | 3 joburi: testele Java (26), verificarea scripturilor bash cu ShellCheck, build-ul imaginii Docker + verificarea că nu rulează ca root |
| De ce `needs`? | ordinea: imaginea se construiește doar dacă testele au trecut |
| De ce `npm ci` / `mvnw` și nu ce am instalat eu? | pe server totul pornește de la zero, cu versiunile fixate în proiect; „la mine merge” nu mai e o scuză |
| Cum faci pipeline-ul mai rapid? | cache pentru dependențe și straturi Docker, joburi în paralel, anulez rulările vechi |
| Unde ții parolele în CI? | în **GitHub Secrets** (criptate, nu apar în loguri), niciodată în cod sau în YAML. În acest pipeline nu am nevoie de niciuna |
| De ce `permissions: contents: read`? | principiul celui mai mic privilegiu: dacă o acțiune externă ar fi compromisă, n-ar putea modifica repository-ul |
| Ai folosit Jenkins / GitLab CI? | nu, dar ideile sunt aceleași: trigger, joburi, pași, artefacte, secrete; diferă doar sintaxa fișierului |

---

## 11. CD: publicarea imaginii în ghcr.io (Ziua 21)

### Ce s-a schimbat
Până la Ziua 20, CI-ul **construia** imaginea doar ca test și apoi o arunca. Acum, dacă totul trece pe `main`, imaginea e **publicată** în **GitHub Container Registry**:

```
ghcr.io/vantohi923/posture-api:latest        ← mereu ultima versiune de pe main
ghcr.io/vantohi923/posture-api:sha-75d2fb5   ← exact codul din commit-ul 75d2fb5
```

Oricine (inclusiv serverul din AWS, la Ziua 23) pornește aplicația doar cu Docker: `docker pull` + `docker run`. Nu are nevoie de cod, JDK sau Maven.

### Drumul complet de la `git push` până la imagine

```mermaid
flowchart LR
    P["git push pe main"] --> T["teste (20)"]
    P --> S["ShellCheck"]
    T --> D["build imagine<br/>+ verific non-root"]
    S --> D
    D --> G["login ghcr.io<br/>(GITHUB_TOKEN)"]
    G --> R["push imagine<br/>latest + sha-..."]
```

### Pașii noi din jobul `docker`

| Pas | Ce face |
|---|---|
| `needs: [teste, scripturi]` | publicarea pornește doar dacă **ambele** joburi au trecut |
| `permissions: packages: write` | doar acest job primește dreptul de a publica; restul pipeline-ului poate doar citi |
| `env: PUBLIC: ...` | `true` doar la push pe `main`; la un pull request imaginea doar se construiește și se verifică, **nu** se publică |
| `docker/metadata-action` | calculează numele și etichetele (`latest`, `sha-...`) și etichetele OCI (din ce repository și din ce commit vine imaginea) |
| `docker/login-action` | login în ghcr.io cu **`GITHUB_TOKEN`** |
| `docker/build-push-action` cu `push: true` | trimite imaginea; straturile vin din cache, deci nu se compilează a doua oară |
| `$GITHUB_STEP_SUMMARY` | scrie pe pagina rulării ce imagine s-a publicat și comanda `docker pull` |

### `GITHUB_TOKEN`: de ce nu am pus nicio parolă
GitHub creează automat, **pentru fiecare rulare**, o cheie temporară (`secrets.GITHUB_TOKEN`), care expiră la finalul rulării. Drepturile ei sunt exact cele din `permissions:`. Deci:
- nu există nicio parolă salvată în cod sau în setări;
- chiar dacă cheia ar apărea undeva, după câteva minute nu mai e bună de nimic.

### De ce două etichete
- **`latest`**: comod (*„dă-mi ultima versiune”*), dar se mută la fiecare push.
- **`sha-75d2fb5`**: nu se schimbă niciodată și arată **exact ce cod** rulează. Dacă versiunea nouă are o problemă, pornesc imaginea veche cu eticheta ei, adică **rollback** în câteva secunde, fără recompilare.

### Verificat
Imaginea descărcată din ghcr.io a pornit pe portul 8083, legată de baza reală (rețeaua `posture-api_default`): `/actuator/health` → `UP`, `/api/stats/daily?date=2026-12-22` → 556 s, 28.1%. Eticheta `org.opencontainers.image.revision` din imagine = hash-ul commit-ului.

### Întrebări de interviu — CD și registry

| Întrebare | Răspuns scurt |
|---|---|
| Ce e un container registry? | un „depozit” de imagini Docker de unde serverele le descarcă (`docker pull`): Docker Hub, GitHub Container Registry, AWS ECR |
| Ce face partea de CD la tine? | după ce testele și ShellCheck trec pe `main`, imaginea e publicată automat în ghcr.io cu `latest` și cu hash-ul commit-ului |
| Cum te autentifici în registry din pipeline? | cu `GITHUB_TOKEN`, cheie temporară per rulare, cu drepturi limitate de `permissions: packages: write`; nicio parolă salvată |
| De ce nu publici la pull request? | codul din PR nu e încă revizuit/acceptat; doar îl verific. Pe `main` ajunge doar cod acceptat |
| Cum faci rollback? | pornesc imaginea cu eticheta `sha-...` a versiunii anterioare; nu recompilez nimic |
| De ce să nu folosești doar `latest` în producție? | nu știi exact ce versiune rulează și se poate schimba sub tine; în producție se folosește o etichetă fixă (sha sau versiune) |
| Continuous Delivery vs Deployment, la tine? | acum am **Delivery**: imaginea e gata de lansat oricând. **Deployment** (pornire automată pe server) vine la AWS |

---

## 12. Securitate: cheia API (Ziua 22)

### Problema
Până acum, oricine știa adresa serverului putea trimite `DELETE /api/sessions/5` sau `PUT /api/settings`. Pe calculatorul meu nu conta; pe internet (AWS) contează.

### Regula
| Cerere | Fără cheie | Cu cheie greșită | Cu cheia corectă |
|---|---|---|---|
| `GET` (citire) | ✅ `200` | ✅ `200` | ✅ `200` |
| `POST`, `PUT`, `PATCH`, `DELETE` (scriere) | ❌ `401` | ❌ `401` | ✅ merge |

Cheia se trimite în header: `X-API-Key: <cheia>`.

**De ce citirile rămân libere?** Dashboard-ul React rulează în browserul oricui îl deschide. Orice cheie pusă în codul lui JavaScript poate fi citită (F12 → Sources). Deci o cheie „ascunsă” în React **nu e secretă**. Am ales: citirile sunt publice (statistici de postură, nimic sensibil), iar scrierile cer cheia, pe care o au doar `app.py` (pe laptopul meu) și eu (o scriu în formularul de setări).

### Cum merge: un FILTRU ([config/ApiKeyFilter.java](src/main/java/com/vantohi/posture_api/config/ApiKeyFilter.java))

```mermaid
flowchart LR
    C["cerere HTTP"] --> F{"ApiKeyFilter<br/>scriere pe /api/** ?"}
    F -- "nu (GET, OPTIONS)" --> K["controller"]
    F -- "da, cheie bună" --> K
    F -- "da, cheie lipsă / greșită" --> R["401 + {error: ...}<br/>controllerul nu e apelat"]
```

Un **filtru** (`OncePerRequestFilter`) rulează **înaintea** controllerului, la fiecare cerere, ca un portar la intrare:
- `shouldNotFilter(...)`: întoarce `true` pentru cererile care **nu** trebuie verificate: tot ce nu e `/api/**` și tot ce nu e scriere. `OPTIONS` trece mereu, fiindcă e întrebarea CORS a browserului și browserul nu trimite cheia la ea.
- `doFilterInternal(...)`: citește headerul. Dacă e bun, `chain.doFilter(...)` dă cererea mai departe. Dacă nu, scrie direct răspunsul `401` cu `{"error": "..."}`, în același format ca restul erorilor.

### Detaliile care contează la interviu
1. **Cheia nu e în cod.** `app.api-key=${API_KEY:cheie-locala-doar-pentru-dezvoltare}`: pe server se setează variabila de mediu `API_KEY`. Valoarea de după `:` merge doar local, iar la pornire serverul scrie un `WARN` dacă o folosește.
2. **Cheie goală = serverul nu pornește.** Dacă `API_KEY` e setată, dar goală, constructorul filtrului aruncă o excepție. E mai bine să nu pornească deloc decât să pornească „deschis” din greșeală (*fail closed*). Verificat: `API_KEY= java -jar ...` → `Variabila API_KEY este goala`, exit 1.
3. **Comparare în timp constant.** `MessageDigest.isEqual(...)` în loc de `equals(...)`. `equals` se oprește la primul caracter diferit, deci o cheie care începe corect ar fi respinsă puțin mai târziu. Cineva care măsoară foarte precis timpul răspunsului ar putea ghici cheia caracter cu caracter (*timing attack*).
4. **CORS + 401.** CORS-ul (`CorsConfig`) se aplică **după** filtru. Fără o corecție, răspunsul 401 n-ar avea antetul CORS, iar browserul ar arăta în dashboard o „eroare CORS” fără mesajul nostru. De aceea filtrul pune el `Access-Control-Allow-Origin` pe 401. Tot pentru CORS, `allowedHeaders(..., "X-API-Key")` îi spune browserului că are voie să trimită headerul.
5. **`/actuator/health` fără detalii** (`show-details=never`): înainte arăta tipul bazei de date, calea de pe disc și spațiul liber. Pe internet, astea ajută un atacator. Acum: doar `{"status":"UP"}`.
6. **Swagger**: [config/OpenApiConfig.java](src/main/java/com/vantohi/posture_api/config/OpenApiConfig.java) descrie schema `apiKey`. În `/swagger-ui.html` apare butonul **Authorize**, unde scriu cheia o singură dată.
7. **Loguri**: fiecare cerere respinsă apare ca `WARN ... Cerere respinsa: PUT /api/settings`. Cheia primită **nu** e scrisă în log.

### Cine trimite cheia
| Client | Cum |
|---|---|
| `app.py` ([client_api.py](https://github.com/vantohi923/posture-monitor-ml/blob/main/src/client_api.py)) | din variabila de mediu `POSTURE_API_KEY`, în headerul fiecărei scrieri; la `401` afișează un mesaj clar |
| dashboard-ul | utilizatorul scrie cheia în formularul de setări (câmp `password`); după o salvare reușită, ea rămâne în `localStorage` |
| Swagger | butonul **Authorize** |
| curl | `curl -X PUT -H "X-API-Key: $API_KEY" -H "Content-Type: application/json" -d '{"alertAfterSeconds":5}' http://localhost:8080/api/settings` |

### Teste ([ApiKeyTest.java](src/test/java/com/vantohi/posture_api/ApiKeyTest.java), 6 teste noi, 26 în total)
fără cheie → 401 (`POST`, `DELETE`); cheie greșită → 401; cheia bună → 201; `GET` fără cheie → 200; preflight CORS fără cheie → 200, iar 401 are antetul CORS; `health` fără `diskSpace`. Testele vechi trimit acum headerul la fiecare scriere.

Verificat și pe serverul real (portul 8081, baza PostgreSQL): `PUT` fără cheie → 401, cu cheie greșită → 401, cu cheia bună → 200, `DELETE` fără cheie → 401, preflight → 200.

### Limitele cheii API (spuse sincer, la interviu contează)
- O singură cheie pentru toți: nu știu **cine** a făcut cererea, doar că avea cheia.
- Dacă cheia scapă, trebuie schimbată peste tot (server, `app.py`, browser).
- Fără HTTPS, cheia circulă în clar prin rețea. Pe AWS (Ziua 24) serverul va fi doar în spatele lui nginx cu **HTTPS**.
- `localStorage` poate fi citit de orice JavaScript din pagină: dacă site-ul ar avea o vulnerabilitate XSS, cheia ar putea fi furată.

**Pasul următor, pentru utilizatori reali:** **Spring Security** cu login și **JWT** (fiecare utilizator are contul lui, token-ul expiră, roluri).

### Întrebări de interviu — securitate

| Întrebare | Răspuns scurt |
|---|---|
| Cum ai securizat API-ul? | un filtru cere headerul `X-API-Key` la orice scriere; fără el → 401. Cheia vine din variabila de mediu `API_KEY`, nu din cod |
| 401 vs 403? | 401 Unauthorized = **nu știu cine ești** (lipsește autentificarea sau e greșită). 403 Forbidden = **știu cine ești, dar n-ai voie** (ex. CORS de pe alt site, sau un utilizator fără rolul necesar) |
| Ce e un filtru în Spring? | cod care rulează înaintea controllerului la fiecare cerere și poate opri cererea; Spring Security e, de fapt, un lanț de filtre |
| De ce nu pui cheia în React? | tot codul din browser poate fi citit de oricine; o cheie din JavaScript nu e secretă |
| Unde ții secretele? | variabile de mediu pe server, GitHub Secrets în CI; niciodată în Git. Dacă un secret a ajuns în Git, îl consider compromis și îl schimb |
| Ce e un timing attack? | ghicirea unui secret din timpul de răspuns; se previne cu comparare în timp constant (`MessageDigest.isEqual`) |
| Ce ai face pentru mai mulți utilizatori? | Spring Security + login + JWT cu expirare, parole cu BCrypt, roluri; cheia API rămâne doar pentru `app.py` (comunicare mașină–mașină) |
| De ce `health` fără detalii? | principiul „expune doar ce trebuie”: informațiile despre sistem ajută un atacator |

---

## 13. AWS: serverul EC2 (Ziua 23)

### Ce am construit

```mermaid
flowchart LR
    L["laptop<br/>(Git Bash)"] -- "SSH :22<br/>doar IP-ul meu" --> E
    I["internet"] -. "8080, 5432: BLOCATE" .-> E
    subgraph E["EC2 posture-server (Ubuntu 24.04, Stockholm)"]
        A["posture-api<br/>127.0.0.1:8080"] --> D[("posture-db<br/>PostgreSQL, doar intern")]
    end
    G["ghcr.io"] -- "docker compose pull" --> A
```

### Pașii, pe scurt

| Pas | Ce am făcut | De ce |
|---|---|---|
| cont | **MFA** (TOTP, aplicația Parole de pe iPhone) + limită lunară de cheltuieli | contul e protejat chiar dacă parola scapă; nu pot avea facturi-surpriză |
| instanța | **t3.micro** (2 vCPU, 1 GB RAM), **Ubuntu 24.04 LTS**, x86_64 | cea mai mică instanță suficientă; LTS = actualizări de securitate ani de zile; x86 pentru că imaginea Docker e x86 |
| cheia SSH | pereche **ED25519**; cheia privată `.pem` doar pe laptop (`chmod 400`), cea publică pusă automat pe server | intru fără parolă; cheia privată nu circulă niciodată prin rețea |
| firewall | **Security Group** `posture-sg`: 22 doar de la IP-ul meu (`/32`), 80 și 443 de oriunde | doar ce trebuie e deschis; 8080 și 5432 rămân închise |
| disc | 20 GB **gp3**, **criptat** (KMS, cheia `aws/ebs`), `Delete on termination` | datele criptate „la odihnă”; la ștergerea instanței nu rămâne un disc uitat care costă |
| rol IAM | **niciunul** („default AWS service access” nebifat) | serverul nu are nevoie de alte servicii AWS → least privilege |
| pe server | `apt update && apt upgrade`; **swap 2 GB**; `docker.io` + `docker-compose-v2`; `usermod -aG docker ubuntu` | sistem la zi; 1 GB RAM e puțin pentru Java + PostgreSQL; docker fără `sudo` |
| aplicația | `deploy/docker-compose.yml` + `.env` cu secrete din `openssl rand -hex 32` | imaginea vine gata făcută din ghcr.io; secretele nu sunt în Git |

### `deploy/docker-compose.yml` vs cel local

| | local (`docker-compose.yml`) | server (`deploy/docker-compose.yml`) |
|---|---|---|
| serverul Java | `build: .` (din cod) | `image: ghcr.io/vantohi923/posture-api` |
| parole | `posture` (doar de test) | din `.env`: `${DB_PASSWORD:?...}` = **obligatoriu**, altfel nu pornește |
| porturi | 5433 și 8080 deschise pe laptop | baza: **niciun port**; Java: `127.0.0.1:8080` (doar de pe server) |
| după restart | pornești manual | `restart: unless-stopped` |
| memorie Java | implicit | `JAVA_TOOL_OPTIONS: -Xmx256m` (serverul are 1 GB) |

### Verificat
- pe server: `docker compose ps` → ambele **Up**, baza **healthy**; `curl localhost:8080/actuator/health` → `UP`; `/api/settings` → `{"id":1,"alertAfterSeconds":3}` (Flyway a creat schema în baza nouă);
- din internet: `curl http://56.228.31.243:8080` → **nu răspunde** (corect).

### Comenzi utile pe server
```bash
ssh -i ~/.ssh/posture-key.pem ubuntu@<IP>         # conectare
cd ~/posture && docker compose ps                  # stare
docker compose logs -f api                         # loguri live (Ctrl+C = ieșire)
docker compose pull && docker compose up -d        # actualizare la ultima imagine
IMAGE_TAG=sha-xxxxxxx docker compose up -d         # rollback la o versiune anume
free -h; df -h /; docker stats --no-stream         # memorie, disc, consum pe container
```

### Costuri și oprire
~13 $/lună dacă rulează non-stop (instanța ~8 $, IP public ~3,6 $, disc ~1,7 $), plătite din credite. **Stop** = plătesc doar discul (IP-ul public se schimbă la pornire); **Terminate** = șters definitiv, cost 0.

### Întrebări de interviu — AWS

| Întrebare | Răspuns scurt |
|---|---|
| Ce e EC2? | un server virtual în cloud; aleg sistemul (AMI), mărimea (tipul instanței), discul (EBS) și firewall-ul (Security Group) |
| Ce e un Security Group? | firewall la nivel de instanță, cu reguli „permite”: port + sursă. Al meu: 22 doar de la IP-ul meu, 80/443 public |
| IP public vs privat? | privatul (`172.31.x.x`) e în rețeaua internă AWS (VPC); publicul e adresa de pe internet. Fără Elastic IP, publicul se schimbă la Stop/Start |
| Cum te conectezi la server? | SSH cu cheie: `ssh -i cheie.pem ubuntu@IP`; nu există parolă |
| Unde ții secretele pe server? | în `.env` cu `chmod 600`, generate cu `openssl`, niciodată în Git; Compose refuză să pornească dacă lipsesc (`${VAR:?}`) |
| De ce baza de date nu are port deschis? | nu are nevoie: doar containerul Java vorbește cu ea, prin rețeaua Docker. Mai puțin expus = mai sigur |
| Ce faci dacă serverul rămâne fără memorie? | `free -h`, `docker stats`; am pus swap 2 GB și am limitat heap-ul Java (`-Xmx256m`); altfel o instanță mai mare (t3.small) |
| Cum controlezi costurile? | limită lunară + alerte, instanță mică, opresc ce nu folosesc, `Delete on termination` pe disc |
| Ce ai face diferit într-o firmă? | infrastructura ca cod (Terraform), baza în RDS (backup automat), acces prin SSM în loc de SSH deschis, loguri în CloudWatch |

---

## 14. nginx + HTTPS + domeniu (Ziua 24)

### Drumul unei cereri
```
browser ── https://posture-vali.duckdns.org ──► DNS (DuckDNS): = 13.62.97.231 (Elastic IP)
        ──► Security Group: 443 permis ──► nginx :443 (decriptează TLS cu certificatul Let's Encrypt)
        ──► proxy_pass http://127.0.0.1:8080 ──► posture-api (Docker) ──► PostgreSQL (Docker)
```

| Piesă | Ce face | De ce |
|---|---|---|
| **Elastic IP** | IP public fix, legat de instanță | fără el, IP-ul se schimbă la fiecare Stop/Start și domeniul ar arăta spre altă adresă |
| **DuckDNS** | subdomeniu gratuit: `posture-vali.duckdns.org` → Elastic IP (înregistrare DNS de tip A) | certificatele HTTPS se dau pe nume de domeniu; și un nume e mai ușor de reținut |
| **nginx** | **reverse proxy**: primește cererile pe 80/443 și le trimite la Java pe `127.0.0.1:8080` | Java nu e expus direct; nginx face HTTPS, redirecturi, iar pe viitor cache, limitare de cereri, mai multe aplicații pe același server |
| **certbot + Let's Encrypt** | certificat TLS gratuit (90 de zile), configurează singur nginx pe 443, redirect 301 HTTP → HTTPS | trafic criptat: cheia API nu circulă în clar; fără HTTPS, un dashboard pe `https://` n-ar avea voie să ceară date (*mixed content*) |
| **timer systemd** (`certbot.timer`) | reînnoiește certificatul automat, înainte de expirare | nu trebuie să-mi amintesc la fiecare 90 de zile |

Configurația nginx (`/etc/nginx/sites-available/posture`, activată prin legătură în `sites-enabled/`):
```nginx
server {
    listen 80;
    server_name posture-vali.duckdns.org;
    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;                       # IP-ul real al clientului
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;                    # http sau https
    }
}
```
Certbot a adăugat apoi blocul `listen 443 ssl` cu calea certificatului și redirecționarea de pe 80.

**Verificat din internet:** `https://.../actuator/health` → 200 `UP`; `http://...` → 301 spre `https://`; certificatul emis de Let's Encrypt.

### Comenzi
```bash
sudo nginx -t                          # verifică configurația ÎNAINTE de reload
sudo systemctl reload nginx            # aplică fără să întrerupă conexiunile
sudo tail -f /var/log/nginx/access.log # cine accesează serverul
sudo certbot certificates              # certificatele și data expirării
sudo certbot renew --dry-run           # test de reînnoire
systemctl list-timers | grep certbot   # când rulează reînnoirea automată
```

### Întrebări de interviu — nginx, DNS, HTTPS

| Întrebare | Răspuns scurt |
|---|---|
| Ce e un reverse proxy? | un server care stă în fața aplicației: primește cererile clienților și le trimite aplicației (nginx → Java). Clientul vorbește doar cu nginx |
| Forward vs reverse proxy? | forward = în fața **clienților** (ex. proxy-ul unei firme spre internet); reverse = în fața **serverelor** |
| Ce face DNS? | traduce un nume (`posture-vali.duckdns.org`) într-o adresă IP; înregistrarea de tip **A** = nume → IPv4 |
| Cum funcționează HTTPS, pe scurt? | TLS: serverul arată un certificat semnat de o autoritate în care browserul are încredere (Let's Encrypt); se negociază o cheie de sesiune, apoi tot traficul e criptat |
| Cum a verificat Let's Encrypt că domeniul e al tău? | provocarea **HTTP-01**: certbot pune un fișier temporar pe server, iar Let's Encrypt îl cere prin `http://domeniu/.well-known/acme-challenge/...` |
| De ce certificate de 90 de zile? | dacă o cheie scapă, e validă puțin timp; reînnoirea e automată, deci nu deranjează |
| De ce `nginx -t` înainte de reload? | o greșeală de sintaxă ar opri nginx; testul o prinde înainte |
| `reload` vs `restart`? | reload aplică noua configurație fără să închidă conexiunile existente; restart oprește și pornește procesul |
| Ce e mixed content? | o pagină HTTPS care încarcă date de pe HTTP; browserul le blochează, deci și API-ul trebuie să fie pe HTTPS |

---

## 15. Deploy automat și backup zilnic (Ziua 25)

### Ideea: „pull”, nu „push”
Varianta obișnuită de deploy e **push**: GitHub Actions intră prin SSH pe server și rulează comenzile. La mine portul 22 e deschis **doar pentru IP-ul meu**, iar GitHub ar avea nevoie de el deschis pentru oricine, plus de cheia serverului salvată în GitHub.

Am ales **pull**: serverul **întreabă singur**, la fiecare 5 minute, dacă în ghcr.io a apărut o imagine nouă. Nu deschid niciun port în plus și nu țin niciun secret în GitHub: serverul doar citește o imagine publică. (Așa funcționează și unelte ca Watchtower sau ArgoCD.)

```
git push ─► GitHub Actions: teste + ShellCheck ─► imagine nouă în ghcr.io
                                                         ▲
server: posture-update.timer (la 5 min) ─► update.sh ────┘ docker compose pull
         └─ imagine nouă? ─► recreez api ─► aștept health = UP ─► șterg imaginile vechi
```

**Dezavantaj, spus sincer:** până la 5 minute întârziere, iar dacă versiunea nouă nu pornește, nu se face rollback singur (update.sh doar raportează eroarea; rollback manual cu `IMAGE_TAG=sha-...`).

### Fișierele din `deploy/`

| Fișier | Ce face |
|---|---|
| [update.sh](deploy/update.sh) | `docker compose pull` → `up -d` → compară ID-ul imaginii înainte/după → dacă e nouă, așteaptă `health` = UP (max. 2 min) → `docker image prune` |
| [posture-update.service](deploy/posture-update.service) | unitate systemd `Type=oneshot`: rulează o dată `update.sh`, ca utilizatorul `ubuntu` |
| [posture-update.timer](deploy/posture-update.timer) | „cron-ul lui systemd”: pornește serviciul la 2 min după boot, apoi la fiecare 5 min |
| [install.sh](deploy/install.sh) | instalarea pe server, **idempotentă** (o poți rula de oricâte ori): fus orar, descarcă fișierele, instalează timer-ul, pune linia de backup în `crontab`; nu atinge `.env` și nici datele |

### Backup zilnic
`scripts/backup.sh` din **Ziua 16** (același script ca pe laptop) rulează pe server din **cron**, la **03:15**, și păstrează ultimele **7** copii comprimate (`backups/`, `chmod 700`). Linia din `crontab`:
```
15 3 * * * /home/ubuntu/posture/scripts/backup.sh -k 7 >> /home/ubuntu/posture/backups/cron.log 2>&1
```
`>> ... 2>&1` = și mesajele normale, și erorile ajung în `cron.log` (cron nu are terminal).

**Limita:** copiile stau pe **același disc** cu baza de date. Dacă se strică discul sau șterg instanța, se pierd și ele. Pasul următor ar fi copierea lor în **S3** (alt serviciu, altă locație).

### cron vs timer systemd (le folosesc pe amândouă)
| | cron | timer systemd |
|---|---|---|
| sintaxă | 5 câmpuri: `15 3 * * *` | fișier `.timer` (`OnUnitActiveSec=5min`) |
| loguri | trebuie redirecționate (`>> fișier 2>&1`) | automat în jurnal: `journalctl -u posture-update` |
| dependențe | nu | `After=docker.service`, `Requires=docker.service` |
| unde l-am folosit | backup (clasic, apare des la interviuri) | deploy (modern, standard pe Ubuntu) |

### Două bug-uri găsite azi
1. **Fusul orar.** În producție, o sesiune pornită la 01:54 apărea „ieri, 23:54”. Containerul Java rula în UTC, iar `app.py` trimite ora României: ora sesiunii (pusă de server) și ora perioadelor (puse de laptop) erau în fusuri diferite. Rezolvare: `-Duser.timezone=Europe/Bucharest` pentru JVM. Varianta „de manual” într-o aplicație mare: totul în **UTC** (`Instant`), convertit în ora locală doar la afișare.
2. **SIGPIPE + `pipefail`** (prins de ShellCheck, SC2337): `curl ... | grep -q UP` putea raporta eroare deși serverul era UP, pentru că `grep -q` iese la prima potrivire și `curl` primește SIGPIPE. Rezolvare: răspunsul într-o variabilă, apoi `grep -q ... <<< "$response"`.

### Comenzi pe server
```bash
systemctl list-timers | grep posture       # când rulează următoarea verificare
journalctl -u posture-update -n 20         # ce a făcut (Nimic nou / Imagine noua ... OK)
sudo systemctl start posture-update        # forțez o verificare acum
crontab -l                                 # linia backup-ului
ls -lh ~/posture/backups/                  # copiile
tail ~/posture/backups/backup.log
```

### Întrebări de interviu — deploy și operare

| Întrebare | Răspuns scurt |
|---|---|
| Cum ajunge codul tău în producție? | push pe `main` → CI: teste, ShellCheck, imagine Docker în ghcr.io → serverul o descarcă singur în ≤5 min (timer systemd), recreează containerul și verifică `health` |
| Push vs pull deploy? | push: CI-ul intră pe server (are nevoie de acces și chei); pull: serverul își ia singur versiunea nouă (fără porturi deschise, fără secrete în CI), dar cu o mică întârziere |
| Cum faci rollback? | `IMAGE_TAG=sha-<commit bun>` în `.env`, apoi `docker compose up -d`; imaginea veche e încă în ghcr.io |
| Ce e un timer systemd? | o unitate care pornește un serviciu la intervale sau la ore fixe, ca cron, dar cu loguri în `journalctl` și dependențe între servicii |
| Ce înseamnă idempotent? | un script care dă același rezultat oricâte ori îl rulezi (install.sh: a doua oară doar aduce fișierele la zi) |
| Cum ai backup la baza din producție? | `pg_dump` comprimat, zilnic din cron, ultimele 7 copii, verificate cu `gzip -t`; următorul pas: copie în S3, pentru că acum stau pe același disc |
| Ce problemă ai avut în producție? | fusul orar: containerul în UTC, clientul în ora României; am aflat-o pentru că datele din dashboard nu se potriveau cu realitatea |
