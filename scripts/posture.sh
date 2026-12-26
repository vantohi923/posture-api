#!/bin/bash
# =====================================================================================
# Ziua 15: scriptul principal: pornesc, opresc și verific tot sistemul dintr-o singură comandă.
#
# Utilizare:  ./scripts/posture.sh <comanda> [argumente]
#   start            pornește baza de date + serverul (în Docker) și așteaptă să fie gata
#   stop             oprește serverul curat (SIGTERM) și baza de date
#   status           starea containerelor, a serverului și procesele din container
#   logs [N]         ultimele N linii din logul serverului (implicit 50)
#   errors           câte linii WARN / ERROR are logul și care sunt ultimele
#   export           toate perioadele de postură, în format CSV, la ieșirea standard (stdout)
#   help             acest mesaj
#
# Exemple:
#   ./scripts/posture.sh start
#   ./scripts/posture.sh logs 100
#   ./scripts/posture.sh export > perioade.csv
#   ./scripts/posture.sh export | ./scripts/raport.sh        (pipe: ieșirea unuia = intrarea altuia)
# =====================================================================================

# Mă mut în folderul proiectului (părintele lui scripts/), oricare ar fi folderul din care rulez.
# $0 = calea scriptului, dirname = folderul lui
cd "$(dirname "$0")/.." || exit 1

# Valorile implicite pot fi schimbate din variabile de mediu: API_URL=http://server:8080 ./scripts/posture.sh status
API_URL="${API_URL:-http://localhost:8080}"
DB_CONTAINER="${DB_CONTAINER:-posture-db}"
API_CONTAINER="${API_CONTAINER:-posture-api}"
START_TIMEOUT=90   # câte secunde aștept să pornească serverul

# Pe Windows (Git Bash) opresc transformarea automată a căilor de tip /cale (pe Linux nu are efect)
export MSYS_NO_PATHCONV=1

show_help() {
    # sed afișează liniile 3-21 din acest fișier (comentariul de sus), fără "# " de la început
    sed -n '3,21p' "$0" | sed 's/^# \{0,1\}//'
}

# Mesajele de eroare merg pe stderr (>&2), ca să nu se amestece cu datele de pe stdout
error() {
    echo "[ERROR] $1" >&2
}

info() {
    echo "[INFO] $1"
}

# Verific că o comandă există (ex. docker, curl). command -v întoarce 0 dacă o găsește.
require() {
    if ! command -v "$1" > /dev/null 2>&1; then
        error "lipseste comanda '$1'. Instaleaz-o si incearca din nou."
        exit 1
    fi
}

# Serverul e „UP” dacă /actuator/health răspunde cu "status":"UP"
# -s = fără bară de progres, -f = eșuează la cod HTTP de eroare, --max-time = nu aștept la nesfârșit
is_api_up() {
    curl -sf --max-time 3 "$API_URL/actuator/health" | grep -q '"status":"UP"'
}

# Starea unui container: running / exited / ... sau "lipseste" dacă nu există
container_state() {
    local state
    # dacă docker inspect eșuează (cod de ieșire != 0), containerul nu există
    if state=$(docker inspect -f '{{.State.Status}}' "$1" 2> /dev/null); then
        echo "$state"
    else
        echo "lipseste"
    fi
}

cmd_start() {
    require docker
    require curl

    info "pornesc baza de date si serverul (prima data dureaza cateva minute: se construieste imaginea)..."
    if ! docker compose --profile app up -d --build; then
        error "docker compose nu a reusit. Este pornit Docker Desktop?"
        exit 1
    fi

    # Aștept într-o buclă, cel mult START_TIMEOUT secunde, să răspundă serverul
    info "astept serverul pe $API_URL ..."
    local waited=0
    while ! is_api_up; do
        if [ "$waited" -ge "$START_TIMEOUT" ]; then
            error "serverul nu a pornit in $START_TIMEOUT s. Vezi logul: ./scripts/posture.sh logs"
            exit 1
        fi
        sleep 2
        waited=$((waited + 2))
        echo -n "."
    done
    echo
    info "gata in ~${waited} s. Swagger: $API_URL/swagger-ui.html"
}

cmd_stop() {
    require docker
    # docker compose stop trimite SIGTERM procesului principal din container (java),
    # așteaptă cel mult stop_grace_period (docker-compose.yml), apoi trimite SIGKILL.
    # Spring Boot prinde SIGTERM și termină întâi cererile începute (server.shutdown=graceful).
    info "opresc serverul si baza de date (SIGTERM, oprire curata)..."
    docker compose --profile app stop
    info "oprite. Datele raman in volumul posture-data."
}

cmd_status() {
    require docker
    require curl

    echo "Containere:"
    printf "  %-18s %s\n" "$DB_CONTAINER" "$(container_state "$DB_CONTAINER")"
    printf "  %-18s %s\n" "$API_CONTAINER" "$(container_state "$API_CONTAINER")"

    echo "Server ($API_URL):"
    if is_api_up; then
        echo "  UP"
    else
        echo "  DOWN (poate rulezi serverul cu mvnw, nu in Docker? atunci verifica portul 8080)"
    fi

    # Procesele care rulează în containerul serverului (ca ps, dar din afara containerului)
    if [ "$(container_state "$API_CONTAINER")" = "running" ]; then
        echo "Procese in $API_CONTAINER:"
        docker top "$API_CONTAINER" -o pid,user,etime,args | sed 's/^/  /'
    fi
}

cmd_logs() {
    require docker
    local lines="${1:-50}"
    # Validez argumentul cu o expresie regulată: doar cifre
    if ! [[ "$lines" =~ ^[0-9]+$ ]]; then
        error "numarul de linii trebuie sa fie un numar intreg (ai dat: '$lines')"
        exit 1
    fi
    docker logs --tail "$lines" "$API_CONTAINER"
}

cmd_errors() {
    require docker
    # 2>&1: docker logs scrie o parte pe stderr; le adun pe amândouă ca să le pot filtra cu grep
    local log
    log=$(docker logs "$API_CONTAINER" 2>&1) || { error "containerul $API_CONTAINER nu exista"; exit 1; }

    local warns errors
    warns=$(echo "$log" | grep -c " WARN ")
    errors=$(echo "$log" | grep -c " ERROR ")
    echo "WARN: $warns   ERROR: $errors"

    if [ "$errors" -gt 0 ]; then
        echo "Ultimele 5 erori:"
        echo "$log" | grep " ERROR " | tail -n 5
    fi
}

cmd_export() {
    require docker
    # \copy ... TO STDOUT WITH CSV HEADER = psql scrie rezultatul ca CSV pe ieșirea standard.
    # Nu scriu nimic altceva pe stdout, ca rezultatul să poată fi redirecționat (>) sau trimis prin pipe (|).
    docker exec "$DB_CONTAINER" psql -U posture -d posture -q -c \
        "\copy (SELECT session_id, posture, started_at, duration_seconds FROM posture_events ORDER BY started_at) TO STDOUT WITH CSV HEADER"
}

# ---------- programul principal ----------
# $# = câte argumente am primit, $1 = primul, shift = îl scot pe primul și restul „se mută” la stânga
if [ $# -eq 0 ]; then
    show_help
    exit 1
fi

command="$1"
shift

case "$command" in
    start)            cmd_start ;;
    stop)             cmd_stop ;;
    status)           cmd_status ;;
    logs)             cmd_logs "$@" ;;
    errors)           cmd_errors ;;
    export)           cmd_export ;;
    help|-h|--help)   show_help ;;
    *)
        error "comanda necunoscuta: '$command'"
        show_help
        exit 1
        ;;
esac
