#!/bin/bash
# =====================================================================================
# Ziua 17: raport în terminal din perioadele de postură (CSV), doar cu unelte Linux:
# grep, cut, sort, uniq, head, wc, awk. Fără Java, fără SQL.
#
# Utilizare:  ./scripts/raport.sh [-z AAAA-LL-ZZ] [fisier.csv]
#   -z zi        doar perioadele din ziua dată (ex. -z 2026-12-22)
#   fisier.csv   de unde citesc; dacă lipsește, citesc de la intrarea standard (stdin)
#
# Formatul CSV (exact ce scoate ./scripts/posture.sh export):
#   session_id,posture,started_at,duration_seconds
#   5,drept,2026-12-22 20:34:13.068542,4
#
# Exemple:
#   ./scripts/posture.sh export | ./scripts/raport.sh          (pipe, fără fișier intermediar)
#   ./scripts/posture.sh export > perioade.csv && ./scripts/raport.sh -z 2026-12-22 perioade.csv
# =====================================================================================

show_help() {
    sed -n '3,17p' "$0" | sed 's/^# \{0,1\}//'
}

error() {
    echo "[ERROR] $1" >&2
}

day=""
while getopts "z:h" option; do
    case "$option" in
        z) day="$OPTARG" ;;
        h) show_help; exit 0 ;;
        *) show_help; exit 1 ;;
    esac
done
# După getopts, OPTIND arată unde încep argumentele „normale”; shift le aduce pe poziția $1
shift $((OPTIND - 1))

# Expresie regulată pentru o dată: 4 cifre - 2 cifre - 2 cifre
if [ -n "$day" ] && ! [[ "$day" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]]; then
    error "data trebuie sa fie de forma AAAA-LL-ZZ (ai dat: '$day')"
    exit 1
fi

input="${1:--}"   # dacă nu am primit fișier, "-" = stdin
if [ "$input" != "-" ] && [ ! -r "$input" ]; then
    error "nu pot citi fisierul '$input'"
    exit 1
fi

# Citesc totul o singură dată într-un fișier temporar (stdin nu poate fi citit de două ori).
# mktemp creează un nume unic; trap șterge fișierul la ieșire, oricum s-ar termina scriptul.
tmp=$(mktemp)
trap 'rm -f "$tmp"' EXIT

# 1. tail -n +2 = sar peste prima linie (antetul CSV)
# 2. grep -E = păstrez doar liniile valide: număr,postura,data ora,număr
# 3. dacă am primit -z, păstrez doar liniile din ziua aceea (",2026-12-22 ")
cat "$input" | tail -n +2 \
    | grep -E '^[0-9]+,(drept|cocosat|aplecat),[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9:.]+,[0-9]+$' \
    | grep -F ",${day}" > "$tmp"

lines=$(wc -l < "$tmp")
if [ "$lines" -eq 0 ]; then
    echo "Nicio perioada gasita${day:+ in ziua $day}."
    exit 0
fi

sessions=$(cut -d, -f1 "$tmp" | sort -u | wc -l)
echo "================ Raport postura ${day:+(ziua $day)} ================"
echo "Perioade: $lines   Sesiuni: $sessions"
echo

# ---------- Pe posturi ----------
# awk citește linie cu linie; -F, = câmpurile sunt despărțite prin virgulă ($1 = sesiune, $2 = postura, $4 = secunde).
# Tablourile asociative sec[] și cnt[] adună pe fiecare postură; blocul END rulează după ultima linie.
echo "Pe posturi:"
printf "  %-8s %8s %9s %7s\n" "postura" "perioade" "secunde" "procent"
awk -F, '
    { sec[$2] += $4; cnt[$2]++; total += $4 }
    END {
        for (p in sec) {
            printf "  %-8s %8d %9d %6.1f%%\n", p, cnt[p], sec[p], 100 * sec[p] / total
        }
    }' "$tmp" | sort    # sort: ordinea din „for (p in sec)” nu e garantată

echo

# ---------- Pe zile ----------
# substr($3, 1, 10) = primele 10 caractere din data și ora = doar ziua
echo "Pe zile:"
awk -F, '
    {
        zi = substr($3, 1, 10)
        total[zi] += $4
        if ($2 != "drept") gresit[zi] += $4
    }
    END {
        for (zi in total) {
            printf "  %s  total %6d s   gresit %5.1f%%\n", zi, total[zi], 100 * gresit[zi] / total[zi]
        }
    }' "$tmp" | sort

echo

# ---------- Cele mai lungi perioade greșite ----------
# grep -v = liniile care NU conțin ",drept,"; sort -t, -k4,4nr = după coloana 4, numeric, descrescător
echo "Top 3 cele mai lungi perioade gresite:"
grep -v ',drept,' "$tmp" | sort -t, -k4,4nr | head -n 3 \
    | awk -F, '{ printf "  sesiunea %-4s %-8s %s  %d s\n", $1, $2, substr($3, 1, 19), $4 }'

echo

# ---------- Ce postură urmează după „cocosat”? ----------
# sort: întâi după sesiune (numeric), apoi după oră -> perioadele fiecărei sesiuni, în ordine;
# awk afișează perechea (anterioară -> curentă) doar dacă sunt din ACEEAȘI sesiune;
# sort | uniq -c numără de câte ori apare fiecare pereche; sort -nr = cele mai dese primele
echo "Dupa 'cocosat' urmeaza:"
sort -t, -k1,1n -k3,3 "$tmp" \
    | awk -F, '$1 == prev_session && prev_posture == "cocosat" { print prev_posture " -> " $2 }
               { prev_session = $1; prev_posture = $2 }' \
    | sort | uniq -c | sort -nr | sed 's/^ */  /'
