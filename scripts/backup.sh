#!/bin/bash
# =====================================================================================
# Ziua 16: copie de siguranță a bazei de date, comprimată, cu păstrarea doar a ultimelor N copii.
#
# Utilizare:  ./scripts/backup.sh [-d folder] [-k numar] [-h]
#   -d folder   unde salvez copiile (implicit: backups/)
#   -k numar    câte copii păstrez; cele mai vechi se șterg (implicit: 7)
#   -h          acest mesaj
#
# Rezultat:   backups/posture_2026-12-26_03-00-00.sql.gz   + o linie în backups/backup.log
#
# Rulare automată în fiecare noapte la 03:00, cu cron (pe Linux):  crontab -e  și adaug linia
#   0 3 * * * /home/posture/posture-api/scripts/backup.sh >> /home/posture/backup-cron.log 2>&1
#   (minut oră zi-din-lună lună zi-din-săptămână comandă)
# =====================================================================================

cd "$(dirname "$0")/.." || exit 1
export MSYS_NO_PATHCONV=1

DB_CONTAINER="${DB_CONTAINER:-posture-db}"
BACKUP_DIR="backups"
KEEP=7

show_help() {
    sed -n '3,16p' "$0" | sed 's/^# \{0,1\}//'
}

error() {
    echo "[ERROR] $1" >&2
}

# Scriu mesajul și pe ecran, și în fișierul de log, cu data și ora în față.
# tee -a = afișează ȘI adaugă (append) în fișier
log() {
    echo "$(date '+%Y-%m-%d %H:%M:%S') $1" | tee -a "$BACKUP_DIR/backup.log"
}

# getopts citește opțiunile de tip -d valoare, -k valoare, -h. ":" după literă = opțiunea are o valoare.
while getopts "d:k:h" option; do
    case "$option" in
        d) BACKUP_DIR="$OPTARG" ;;
        k) KEEP="$OPTARG" ;;
        h) show_help; exit 0 ;;
        *) show_help; exit 1 ;;
    esac
done

if ! [[ "$KEEP" =~ ^[1-9][0-9]*$ ]]; then
    error "-k trebuie sa fie un numar intreg pozitiv (ai dat: '$KEEP')"
    exit 1
fi

if ! command -v docker > /dev/null 2>&1; then
    error "lipseste comanda docker"
    exit 1
fi

# docker inspect întoarce cod de ieșire diferit de 0 dacă containerul nu există
if [ "$(docker inspect -f '{{.State.Running}}' "$DB_CONTAINER" 2> /dev/null)" != "true" ]; then
    error "containerul bazei de date ($DB_CONTAINER) nu ruleaza. Porneste-l: docker compose up -d"
    exit 1
fi

# mkdir -p = creez folderul (și părinții lui) doar dacă nu există; fără eroare dacă există
mkdir -p "$BACKUP_DIR"
# Backup-urile conțin datele mele: doar eu (proprietarul) le pot citi și scrie -> 700 la folder
chmod 700 "$BACKUP_DIR"

file="$BACKUP_DIR/posture_$(date '+%Y-%m-%d_%H-%M-%S').sql.gz"

# pg_dump scrie toată baza ca text SQL pe stdout -> pipe în gzip -> fișierul comprimat.
# set -o pipefail: fără el, codul de ieșire al pipe-ului ar fi doar al lui gzip (care reușește mereu).
set -o pipefail
if ! docker exec "$DB_CONTAINER" pg_dump -U posture -d posture | gzip > "$file"; then
    error "pg_dump a esuat; sterg fisierul incomplet"
    rm -f "$file"
    exit 1
fi

# -s = fișierul există și NU e gol; gzip -t = verific că arhiva nu e coruptă
if [ ! -s "$file" ] || ! gzip -t "$file"; then
    error "copia $file e goala sau corupta"
    rm -f "$file"
    exit 1
fi
chmod 600 "$file"   # rw------- : doar proprietarul

size=$(du -h "$file" | cut -f1)
log "OK $file ($size)"

# Păstrez doar ultimele KEEP copii.
# ls -1t = câte una pe linie, cele mai noi primele; tail -n +8 = de la a 8-a linie încolo (cele vechi)
# (ShellCheck recomandă find în loc de ls pentru nume cu spații; aici numele le generez eu, fără spații)
# shellcheck disable=SC2012
old_files=$(ls -1t "$BACKUP_DIR"/posture_*.sql.gz | tail -n +$((KEEP + 1)))
for old in $old_files; do
    rm -f "$old"
    log "STERS (mai vechi decat ultimele $KEEP) $old"
done

# shellcheck disable=SC2012
count=$(ls -1 "$BACKUP_DIR"/posture_*.sql.gz | wc -l)
echo "Copii pastrate: $count (maxim $KEEP)"
