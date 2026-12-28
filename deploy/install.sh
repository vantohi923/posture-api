#!/usr/bin/env bash
#
# Ziua 25: instalarea pe serverul din AWS (Ubuntu). Se rulează din ~/posture:
#
#   curl -fsSLO https://raw.githubusercontent.com/vantohi923/posture-api/main/deploy/install.sh
#   bash install.sh
#
# Se poate rula de mai multe ori (e „idempotent”): la a doua rulare doar aduce fișierele la zi.
# NU atinge .env (secretele) și nici datele din baza de date.
#
# Ce face:
#   1. fusul orar al serverului = Europe/Bucharest (loguri, cron și backup-uri în ora României)
#   2. descarcă din GitHub: docker-compose.yml, update.sh și scripts/backup.sh
#   3. deploy automat: instalează și pornește timer-ul systemd posture-update (la fiecare 5 minute)
#   4. backup automat: o linie în crontab -> backup.sh în fiecare noapte la 03:15, păstrează 7 copii

set -euo pipefail

REPO_RAW="https://raw.githubusercontent.com/vantohi923/posture-api/main"
DIR="$HOME/posture"

if [ ! -f "$DIR/.env" ]; then
    echo "[ERROR] lipseste $DIR/.env (secretele). Vezi deploy/.env.example" >&2
    exit 1
fi
cd "$DIR"

echo "1. Fusul orar: Europe/Bucharest"
sudo timedatectl set-timezone Europe/Bucharest

echo "2. Descarc fisierele din GitHub"
mkdir -p scripts
curl -fsSL "$REPO_RAW/deploy/docker-compose.yml" -o docker-compose.yml
curl -fsSL "$REPO_RAW/deploy/update.sh" -o update.sh
curl -fsSL "$REPO_RAW/scripts/backup.sh" -o scripts/backup.sh
chmod +x update.sh scripts/backup.sh

echo "3. Deploy automat (timer systemd)"
for unit in posture-update.service posture-update.timer; do
    curl -fsSL "$REPO_RAW/deploy/$unit" | sudo tee "/etc/systemd/system/$unit" > /dev/null
done
sudo systemctl daemon-reload                     # systemd recitește fișierele .service / .timer
sudo systemctl enable --now posture-update.timer # pornește acum și după fiecare restart

echo "4. Backup automat (cron, 03:15 in fiecare noapte)"
cron_line="15 3 * * * $DIR/scripts/backup.sh -k 7 >> $DIR/backups/cron.log 2>&1"
# păstrez restul crontab-ului, înlocuiesc doar linia veche a backup-ului (dacă există)
{ crontab -l 2> /dev/null | grep -v 'scripts/backup.sh' || true; echo "$cron_line"; } | crontab -
mkdir -p backups && chmod 700 backups

echo "5. Aplic docker-compose.yml (recreeaza doar ce s-a schimbat)"
docker compose up -d

echo
echo "Gata. Verificari:"
echo "  systemctl list-timers | grep posture   # cand ruleaza urmatoarea actualizare"
echo "  journalctl -u posture-update -n 20     # ce a facut actualizarea"
echo "  crontab -l                             # linia backup-ului"
echo "  ./scripts/backup.sh -k 7               # un backup acum, de proba"
