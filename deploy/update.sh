#!/usr/bin/env bash
#
# Ziua 25: deploy automat (modelul „pull”).
# Rulat de systemd la fiecare 5 minute (posture-update.timer), pe serverul din AWS.
#
#   1. descarcă din ghcr.io imaginea posture-api, dacă s-a publicat una nouă (după un push pe main);
#   2. dacă imaginea s-a schimbat, recreează containerul api (baza de date rămâne neatinsă);
#   3. așteaptă ca serverul să răspundă „UP”; dacă nu, iese cu eroare (systemd marchează „failed”);
#   4. șterge imaginile vechi, ca să nu se umple discul.
#
# De ce „pull” și nu „push” (GitHub intră prin SSH pe server)?
#   - SSH e deschis doar pentru IP-ul meu; GitHub ar avea nevoie de portul 22 deschis pentru oricine
#   - nu țin nicio cheie a serverului în GitHub: serverul doar CITEȘTE o imagine publică
#
# Rulare manuală:  ./update.sh        Loguri:  journalctl -u posture-update -n 20

set -euo pipefail
cd "$(dirname "$0")"

HEALTH_URL="http://127.0.0.1:8080/actuator/health"

# ID-ul imaginii pe care rulează acum containerul (sau „niciuna” la prima pornire)
before=$(docker inspect -f '{{.Image}}' posture-api 2> /dev/null || echo "niciuna")

docker compose pull -q api
docker compose up -d   # dacă imaginea și setările sunt aceleași, nu face nimic

after=$(docker inspect -f '{{.Image}}' posture-api)

if [ "$before" = "$after" ]; then
    echo "Nimic nou (imaginea ${after:7:12})"
    exit 0
fi

echo "Imagine noua: ${before:7:12} -> ${after:7:12}. Astept sa porneasca serverul..."

# Java are nevoie de ~15-30 s; încerc timp de 2 minute
for _ in $(seq 1 24); do
    # Răspunsul îl pun întâi într-o variabilă. Cu „curl | grep -q” + pipefail, grep -q se oprește
    # la prima potrivire, curl primește SIGPIPE și pipe-ul ar raporta eroare deși serverul e UP.
    response=$(curl -sf --max-time 3 "$HEALTH_URL" || true)
    if grep -q '"status":"UP"' <<< "$response"; then
        echo "OK: serverul raspunde UP"
        docker image prune -f > /dev/null
        exit 0
    fi
    sleep 5
done

echo "EROARE: serverul nu raspunde UP dupa 2 minute. Loguri: docker compose logs api" >&2
echo "Rollback: IMAGE_TAG=sha-<commitul-bun> in .env, apoi docker compose up -d" >&2
exit 1
