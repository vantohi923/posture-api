#!/bin/bash
# =====================================================================================
# Ziua 16: refac baza de date dintr-o copie făcută cu backup.sh.
#
# Utilizare:  ./scripts/restore.sh <fisier.sql.gz> [nume_baza]
#   fisier.sql.gz   copia din backups/
#   nume_baza       în ce bază o pun (implicit: posture_restore, o bază NOUĂ, separată)
#
# Exemple:
#   ./scripts/restore.sh backups/posture_2026-12-26_03-00-00.sql.gz
#       -> creează baza posture_restore și verific datele în ea, fără să ating baza reală
#   ./scripts/restore.sh backups/posture_2026-12-26_03-00-00.sql.gz posture
#       -> ÎNLOCUIEȘTE baza reală (cere confirmare; serverul trebuie oprit înainte)
# =====================================================================================

cd "$(dirname "$0")/.." || exit 1
export MSYS_NO_PATHCONV=1

DB_CONTAINER="${DB_CONTAINER:-posture-db}"

show_help() {
    sed -n '3,15p' "$0" | sed 's/^# \{0,1\}//'
}

error() {
    echo "[ERROR] $1" >&2
}

# psql în container; -v ON_ERROR_STOP=1 = se oprește la prima eroare SQL (cod de ieșire 3)
run_psql() {
    docker exec -i "$DB_CONTAINER" psql -U posture -v ON_ERROR_STOP=1 -q "$@"
}

if [ $# -lt 1 ] || [ "$1" = "-h" ] || [ "$1" = "--help" ]; then
    show_help
    exit 1
fi

file="$1"
target_db="${2:-posture_restore}"

if [ ! -f "$file" ]; then
    error "fisierul '$file' nu exista"
    exit 1
fi
if ! gzip -t "$file" 2> /dev/null; then
    error "'$file' nu e o arhiva .gz valida"
    exit 1
fi
# Numele bazei ajunge în SQL, deci accept doar litere mici, cifre și _
if ! [[ "$target_db" =~ ^[a-z_][a-z0-9_]*$ ]]; then
    error "nume de baza invalid: '$target_db' (doar litere mici, cifre si _)"
    exit 1
fi

# Dacă înlocuiesc baza reală, cer confirmare scrisă (read citește de la tastatură)
if [ "$target_db" = "posture" ]; then
    echo "ATENTIE: baza 'posture' va fi STEARSA si refacuta din $file."
    echo "Opreste serverul inainte (./scripts/posture.sh stop sau Ctrl+C la mvnw)."
    read -r -p "Scrie DA ca sa continui: " answer
    if [ "$answer" != "DA" ]; then
        echo "Anulat."
        exit 0
    fi
fi

echo "[INFO] creez baza goala '$target_db'..."
run_psql -d postgres -c "DROP DATABASE IF EXISTS $target_db;" || exit 1
run_psql -d postgres -c "CREATE DATABASE $target_db;" || exit 1

echo "[INFO] incarc datele din $file..."
# gunzip -c = dezarhivez la stdout (fișierul rămâne neschimbat) -> pipe în psql
set -o pipefail
if ! gunzip -c "$file" | run_psql -d "$target_db" > /dev/null; then
    error "restaurarea a esuat"
    exit 1
fi

# Verificare: câte rânduri are fiecare tabelă în baza refăcută
echo "[INFO] gata. Randuri in '$target_db':"
run_psql -d "$target_db" -c \
    "SELECT 'sessions' AS tabela, COUNT(*) FROM sessions
     UNION ALL SELECT 'posture_events', COUNT(*) FROM posture_events
     UNION ALL SELECT 'settings', COUNT(*) FROM settings;"
