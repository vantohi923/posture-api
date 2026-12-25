-- =====================================================================================
-- Ziua 14: interogări SQL scrise de mână pe datele proiectului (PostgreSQL)
-- Urmează ordinea laboratoarelor de Baze de date (lab. 5 -> 12).
--
-- Cum le rulez:
--   docker exec -it posture-db psql -U posture -d posture
--   apoi copiez câte o interogare (sau: \i /cale/interogari.sql)
--
-- Tabelele:  sessions(id, started_at, ended_at)
--            posture_events(id, session_id -> sessions.id, posture, started_at, duration_seconds)
--            settings(id, alert_after_seconds)
-- View:      session_summary(id, started_at, ended_at, event_count, total_seconds, bad_seconds)
--
-- Diferențe Oracle (laborator) -> PostgreSQL (proiect):
--   SYSDATE -> CURRENT_TIMESTAMP     NVL -> COALESCE      MINUS -> EXCEPT
--   NUMBER -> INTEGER / BIGINT       VARCHAR2 -> VARCHAR  secvențe -> GENERATED ... AS IDENTITY
--   (+) pentru outer join -> se scrie doar LEFT / RIGHT JOIN
-- =====================================================================================


-- ---------- Lab. 5: restricționare și sortare (WHERE, ORDER BY, alias, BETWEEN, IN, LIKE) ----------

-- 1. Perioadele „cocosat” mai lungi de 5 secunde, cele mai lungi primele
SELECT id, session_id, started_at, duration_seconds AS secunde
FROM posture_events
WHERE posture = 'cocosat'
  AND duration_seconds > 5
ORDER BY duration_seconds DESC;

-- 2. Perioadele de postură greșită dintr-un interval de timp
SELECT id, posture, started_at, duration_seconds
FROM posture_events
WHERE posture IN ('cocosat', 'aplecat')
  AND started_at BETWEEN TIMESTAMP '2026-12-22 16:00:00' AND TIMESTAMP '2026-12-22 23:59:59'
ORDER BY started_at;

-- 3. Sesiunile încă deschise (IS NULL, nu „= NULL”!)
SELECT id, started_at
FROM sessions
WHERE ended_at IS NULL;


-- ---------- Lab. 6: funcții de un singur rând (TO_CHAR, ROUND, COALESCE, CASE) ----------

-- 4. Durata fiecărei sesiuni în minute; sesiunile deschise apar cu textul 'in desfasurare'
SELECT id,
       TO_CHAR(started_at, 'DD.MM.YYYY HH24:MI')                       AS pornita,
       COALESCE(TO_CHAR(ended_at, 'HH24:MI'), 'in desfasurare')        AS oprita,
       ROUND(EXTRACT(EPOCH FROM (ended_at - started_at)) / 60, 1)      AS minute
FROM sessions
ORDER BY started_at DESC;

-- 5. Fiecare perioadă etichetată după lungime (CASE = DECODE din Oracle, dar standard)
SELECT id, posture, duration_seconds,
       CASE
           WHEN duration_seconds < 3  THEN 'scurta'
           WHEN duration_seconds < 30 THEN 'medie'
           ELSE 'lunga'
       END AS categorie
FROM posture_events
ORDER BY started_at;


-- ---------- Lab. 7: JOIN-uri (INNER, LEFT OUTER, self-join) ----------

-- 6. Fiecare perioadă împreună cu ora la care a pornit sesiunea ei (INNER JOIN pe cheia străină)
SELECT s.id AS sesiune, s.started_at AS sesiune_pornita, e.posture, e.duration_seconds
FROM sessions s
JOIN posture_events e ON e.session_id = s.id
ORDER BY s.id, e.started_at;

-- 7. Sesiunile FĂRĂ nicio perioadă (LEFT JOIN + IS NULL)
--    Cu JOIN simplu nu le-aș vedea deloc.
SELECT s.id, s.started_at
FROM sessions s
LEFT JOIN posture_events e ON e.session_id = s.id
WHERE e.id IS NULL;

-- 8. SELF-JOIN: perioada imediat următoare din aceeași sesiune
--    (o perioadă „cocosat” urmată direct de „drept” = utilizatorul s-a corectat)
SELECT a.session_id, a.started_at AS cocosat_la, b.started_at AS indreptat_la
FROM posture_events a
JOIN posture_events b
  ON b.session_id = a.session_id
 AND b.started_at = a.started_at + a.duration_seconds * INTERVAL '1 second'
WHERE a.posture = 'cocosat'
  AND b.posture = 'drept';


-- ---------- Lab. 8: funcții de grup (COUNT, SUM, AVG, MIN, MAX, GROUP BY, HAVING) ----------

-- 9. Câte secunde în fiecare postură, în total (asta face și /api/stats/days, pe zile)
SELECT posture,
       COUNT(*)              AS perioade,
       SUM(duration_seconds) AS total_secunde,
       ROUND(AVG(duration_seconds), 1) AS medie_secunde,
       MAX(duration_seconds) AS cea_mai_lunga
FROM posture_events
GROUP BY posture
ORDER BY total_secunde DESC;

-- 10. Pe zile și posturi (exact interogarea din PostureEventRepository)
SELECT CAST(started_at AS DATE) AS zi, posture, SUM(duration_seconds) AS secunde
FROM posture_events
GROUP BY CAST(started_at AS DATE), posture
ORDER BY zi, posture;

-- 11. HAVING = WHERE pentru grupuri: sesiunile cu peste 10 secunde de postură greșită
--     (WHERE filtrează rânduri ÎNAINTE de grupare, HAVING filtrează grupurile DUPĂ)
SELECT session_id, SUM(duration_seconds) AS secunde_gresit
FROM posture_events
WHERE posture <> 'drept'
GROUP BY session_id
HAVING SUM(duration_seconds) > 10
ORDER BY secunde_gresit DESC;


-- ---------- Lab. 9-10: subinterogări (single-row, multiple-row, corelate, EXISTS, WITH) ----------

-- 12. Single-row: perioadele mai lungi decât media tuturor perioadelor
SELECT id, posture, duration_seconds
FROM posture_events
WHERE duration_seconds > (SELECT AVG(duration_seconds) FROM posture_events);

-- 13. Multiple-row cu IN: sesiunile în care a apărut măcar o dată postura „aplecat”
SELECT id, started_at
FROM sessions
WHERE id IN (SELECT session_id FROM posture_events WHERE posture = 'aplecat');

-- 14. Aceeași întrebare cu EXISTS (subinterogare CORELATĂ: folosește s.id din cererea principală)
SELECT s.id, s.started_at
FROM sessions s
WHERE EXISTS (SELECT 1
              FROM posture_events e
              WHERE e.session_id = s.id
                AND e.posture = 'aplecat');

-- 15. Corelată: pentru fiecare sesiune, cea mai lungă perioadă a ei
SELECT e.session_id, e.posture, e.duration_seconds
FROM posture_events e
WHERE e.duration_seconds = (SELECT MAX(e2.duration_seconds)
                            FROM posture_events e2
                            WHERE e2.session_id = e.session_id)
ORDER BY e.session_id;

-- 16. WITH (subinterogare cu nume): procentul de postură greșită pe sesiune,
--     apoi doar sesiunile mai proaste decât media
WITH procente AS (
    SELECT id,
           ROUND(100.0 * bad_seconds / NULLIF(total_seconds, 0), 1) AS procent_gresit
    FROM session_summary
)
SELECT id, procent_gresit
FROM procente
WHERE procent_gresit > (SELECT AVG(procent_gresit) FROM procente)
ORDER BY procent_gresit DESC;

-- 17. Subinterogare în FROM: ziua cu cea mai multă postură greșită
SELECT zi, secunde_gresit
FROM (SELECT CAST(started_at AS DATE) AS zi, SUM(duration_seconds) AS secunde_gresit
      FROM posture_events
      WHERE posture <> 'drept'
      GROUP BY CAST(started_at AS DATE)) pe_zile
ORDER BY secunde_gresit DESC
LIMIT 1;


-- ---------- Lab. 11-12: operatori pe mulțimi (UNION, INTERSECT, EXCEPT) ----------

-- 18. Sesiunile cu „cocosat” DAR fără „aplecat” (EXCEPT = MINUS din Oracle)
SELECT session_id FROM posture_events WHERE posture = 'cocosat'
EXCEPT
SELECT session_id FROM posture_events WHERE posture = 'aplecat';

-- 19. Sesiunile cu AMBELE greșeli
SELECT session_id FROM posture_events WHERE posture = 'cocosat'
INTERSECT
SELECT session_id FROM posture_events WHERE posture = 'aplecat';


-- ---------- Lab. 11-12: DML + tranzacții (BEGIN, SAVEPOINT, ROLLBACK, COMMIT) ----------

-- 20. Exercițiu SIGUR: fac modificări, mă uit la ele, apoi le anulez cu ROLLBACK.
--     Nimic din blocul de mai jos nu rămâne în bază.
BEGIN;

INSERT INTO sessions (started_at, ended_at)
VALUES (CURRENT_TIMESTAMP - INTERVAL '1 minute', CURRENT_TIMESTAMP);

INSERT INTO posture_events (session_id, posture, started_at, duration_seconds)
VALUES ((SELECT MAX(id) FROM sessions), 'drept', CURRENT_TIMESTAMP - INTERVAL '1 minute', 60);

SAVEPOINT dupa_insert;

UPDATE settings SET alert_after_seconds = 10 WHERE id = 1;
SELECT alert_after_seconds FROM settings;            -- văd 10 (doar în tranzacția mea)

ROLLBACK TO SAVEPOINT dupa_insert;                    -- anulez doar UPDATE-ul
SELECT alert_after_seconds FROM settings;            -- iar 3

SELECT * FROM session_summary ORDER BY id DESC LIMIT 1;   -- sesiunea de probă se vede (încă)

ROLLBACK;                                             -- anulez TOT (cu COMMIT ar fi rămas salvat)

-- 21. Constrângerile în acțiune: comenzile de mai jos DAU EROARE, intenționat
-- INSERT INTO posture_events (session_id, posture, started_at, duration_seconds)
--     VALUES (1, 'culcat', CURRENT_TIMESTAMP, 5);     -- posture_events_posture_ck
-- UPDATE settings SET alert_after_seconds = 0;       -- settings_alert_ck
-- DELETE FROM sessions WHERE id = 1;                  -- cheia străină: sesiunea are perioade


-- ---------- Dicționarul de date (ca user_constraints din Oracle, lab. 4) ----------

-- 22. Ce constrângeri am pe tabelele mele
SELECT tc.table_name, tc.constraint_name, tc.constraint_type
FROM information_schema.table_constraints tc
WHERE tc.table_schema = 'public'
  AND tc.table_name IN ('sessions', 'posture_events', 'settings')
ORDER BY tc.table_name, tc.constraint_type;

-- 23. Planul de execuție: folosește baza indexul pe started_at?
--     (pe tabele mici poate alege totuși „Seq Scan”, pentru că e mai rapid să citească tot)
EXPLAIN
SELECT * FROM posture_events
WHERE started_at >= TIMESTAMP '2026-12-22 00:00:00'
  AND started_at <  TIMESTAMP '2026-12-23 00:00:00';
