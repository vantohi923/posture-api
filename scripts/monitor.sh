#!/bin/bash
# =====================================================================================
# Ziua 18: monitorizez serverul la fiecare câteva secunde, până la Ctrl+C (SIGINT) sau kill (SIGTERM).
# La oprire, semnalul e PRINS cu trap: scriptul afișează un rezumat și iese curat, nu se taie la jumătate.
#
# Utilizare:  ./scripts/monitor.sh [-i secunde] [-n verificari] [-h]
#   -i secunde     pauza dintre verificări (implicit 5)
#   -n verificari  câte verificări fac, apoi mă opresc singur (implicit 0 = la nesfârșit)
#
# Fiecare linie merge pe ecran și în logs/monitor.log:
#   2026-12-26 03:00:05  UP    0.012 s   posture-api CPU 0.4%  MEM 210MiB / 15.5GiB   disc liber 120G
#
# Exemple:
#   ./scripts/monitor.sh -i 2
#   ./scripts/monitor.sh -n 3 -i 1
#   ./scripts/monitor.sh &       apoi   kill -TERM <PID>   (PID-ul îl văd cu: jobs -l  sau  ps)
# =====================================================================================

cd "$(dirname "$0")/.." || exit 1
export MSYS_NO_PATHCONV=1

API_URL="${API_URL:-http://localhost:8080}"
API_CONTAINER="${API_CONTAINER:-posture-api}"
LOG_FILE="logs/monitor.log"

interval=5
max_checks=0
checks=0
failures=0
sleep_pid=""

show_help() {
    sed -n '3,18p' "$0" | sed 's/^# \{0,1\}//'
}

error() {
    echo "[ERROR] $1" >&2
}

while getopts "i:n:h" option; do
    case "$option" in
        i) interval="$OPTARG" ;;
        n) max_checks="$OPTARG" ;;
        h) show_help; exit 0 ;;
        *) show_help; exit 1 ;;
    esac
done

if ! [[ "$interval" =~ ^[1-9][0-9]*$ ]]; then
    error "-i trebuie sa fie un numar intreg pozitiv"
    exit 1
fi
if ! [[ "$max_checks" =~ ^[0-9]+$ ]]; then
    error "-n trebuie sa fie un numar intreg (0 = la nesfarsit)"
    exit 1
fi

mkdir -p logs

# Rezumatul de la final: îl afișez și când mă opresc singur, și când primesc un semnal
summary() {
    echo
    echo "Verificari: $checks   Esecuri: $failures   (log: $LOG_FILE)"
}

# Funcția apelată când vine SIGINT (Ctrl+C) sau SIGTERM (kill PID / kill -15 PID).
# Fără trap, scriptul ar fi oprit pe loc, fără rezumat.
# (SIGKILL = kill -9 NU poate fi prins: procesul e oprit de nucleu imediat.)
on_signal() {
    echo
    echo "[INFO] am primit semnalul $1, ma opresc curat..."
    # opresc și procesul copil „sleep”, ca să nu rămână orfan
    if [ -n "$sleep_pid" ]; then kill "$sleep_pid" 2> /dev/null; fi
    summary
    # Cod de ieșire: 0 dacă toate verificările au fost OK, 1 dacă a existat măcar un eșec
    if [ "$failures" -gt 0 ]; then exit 1; fi
    exit 0
}
trap 'on_signal SIGINT' INT
trap 'on_signal SIGTERM' TERM

echo "[INFO] monitorizez $API_URL la fiecare $interval s (PID $$). Oprire: Ctrl+C sau kill -TERM $$"

while true; do
    checks=$((checks + 1))
    now=$(date '+%Y-%m-%d %H:%M:%S')

    # -w '\n%{time_total}' = după răspuns, curl scrie pe o linie nouă cât a durat cererea.
    # tail -n 1 = ultima linie (durata); grep verifică în răspuns că serverul e "UP".
    if response=$(curl -sf --max-time 3 -w '\n%{time_total}' "$API_URL/actuator/health") \
            && echo "$response" | grep -q '"status":"UP"'; then
        state="UP  "
        time_total=$(echo "$response" | tail -n 1)
    else
        state="DOWN"
        time_total="-"
        failures=$((failures + 1))
    fi

    # CPU și memorie ale containerului (doar dacă serverul rulează în Docker)
    usage=""
    if docker inspect "$API_CONTAINER" > /dev/null 2>&1; then
        usage=$(docker stats --no-stream --format '{{.Name}} CPU {{.CPUPerc}}  MEM {{.MemUsage}}' "$API_CONTAINER" 2> /dev/null)
    fi

    # df -h . = spațiul de pe discul folderului curent; awk 'NR==2' = a doua linie, $4 = coloana „Avail”
    disk_free=$(df -h . | awk 'NR == 2 { print $4 }')

    line="$now  $state  ${time_total} s   ${usage:-(server in afara Docker)}   disc liber $disk_free"
    echo "$line" | tee -a "$LOG_FILE"

    if [ "$max_checks" -gt 0 ] && [ "$checks" -ge "$max_checks" ]; then
        summary
        if [ "$failures" -gt 0 ]; then exit 1; fi
        exit 0
    fi

    # sleep în fundal + wait: așa semnalul e tratat imediat, nu abia după ce se termină sleep-ul
    # $! = PID-ul ultimului proces pornit în fundal
    sleep "$interval" &
    sleep_pid=$!
    wait "$sleep_pid"
done
