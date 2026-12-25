-- Ziua 11 - V2: regulile de business puse ȘI în baza de date, nu doar în Java.
-- Chiar dacă cineva scrie direct în bază (psql, alt program), datele greșite sunt refuzate.
-- ALTER TABLE ... ADD CONSTRAINT = adaug o constrângere unei tabele care există deja.

-- Postura poate fi doar una dintre cele trei pe care le recunoaște modelul ML
ALTER TABLE posture_events
    ADD CONSTRAINT posture_events_posture_ck CHECK (posture IN ('drept', 'cocosat', 'aplecat'));

-- O durată nu poate fi negativă
ALTER TABLE posture_events
    ADD CONSTRAINT posture_events_duration_ck CHECK (duration_seconds >= 0);

-- O sesiune nu se poate termina înainte să înceapă (NULL = încă deschisă, e voie)
ALTER TABLE sessions
    ADD CONSTRAINT sessions_ended_after_started_ck CHECK (ended_at IS NULL OR ended_at >= started_at);

-- Aceleași limite ca în SettingsRequest (@Min(1) @Max(600)); și doar rândul cu id = 1
ALTER TABLE settings
    ADD CONSTRAINT settings_alert_ck CHECK (alert_after_seconds BETWEEN 1 AND 600);
ALTER TABLE settings
    ADD CONSTRAINT settings_single_row_ck CHECK (id = 1);

-- INDECȘI: ca un cuprins de carte. Fără index, baza citește TOATE rândurile ca să le găsească pe cele cerute.
-- Statisticile caută după dată: WHERE started_at >= ... AND started_at < ...
CREATE INDEX posture_events_started_at_idx ON posture_events (started_at);
-- Detaliile unei sesiuni caută după sesiune: WHERE session_id = ...
-- (PostgreSQL NU creează singur index pentru FOREIGN KEY, doar pentru PRIMARY KEY și UNIQUE)
CREATE INDEX posture_events_session_id_idx ON posture_events (session_id);
