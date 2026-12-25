-- Ziua 13 - V3: un VIEW = o interogare salvată în bază, folosită ca o tabelă (doar pentru citire).
-- Pentru fiecare sesiune: câte perioade are, câte secunde în total și câte în postură greșită.
--
-- LEFT JOIN (nu JOIN simplu): păstrez și sesiunile FĂRĂ nicio perioadă (apar cu 0).
--   Cu JOIN simplu, o sesiune pornită dar fără date ar dispărea din rezultat.
-- COALESCE(x, 0): SUM pe zero rânduri dă NULL, iar eu vreau 0.
-- CASE: număr în bad_seconds doar perioadele care NU sunt „drept”.

CREATE VIEW session_summary AS
SELECT
    s.id                                   AS id,
    s.started_at                           AS started_at,
    s.ended_at                             AS ended_at,
    COUNT(e.id)                            AS event_count,
    COALESCE(SUM(e.duration_seconds), 0)   AS total_seconds,
    COALESCE(SUM(CASE WHEN e.posture <> 'drept' THEN e.duration_seconds ELSE 0 END), 0) AS bad_seconds
FROM sessions s
LEFT JOIN posture_events e ON e.session_id = s.id
GROUP BY s.id, s.started_at, s.ended_at;
