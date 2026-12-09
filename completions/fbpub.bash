# bash completion for the fbpub CLI
# Auto-loaded by bash-completion when placed at
#   ~/.local/share/bash-completion/completions/fbpub

_fbpub_json="$HOME/.firebase-publisher/projects.json"

# One project name per line (tolerates spaces in names).
_fbpub_names() {
    [ -f "$_fbpub_json" ] || return 0
    grep -oE '"name"[[:space:]]*:[[:space:]]*"[^"]*"' "$_fbpub_json" \
        | sed -E 's/.*:[[:space:]]*"([^"]*)"/\1/'
}

# Flavors, one per line (or, with 2nd arg "apps", Firebase app packages) of a project (via python3).
_fbpub_flavors_for() {
    local proj="$1" what="${2:-flavors}"
    [ -n "$proj" ] && [ -f "$_fbpub_json" ] || return 0
    command -v python3 >/dev/null 2>&1 || return 0
    python3 - "$proj" "$what" <<'PY' 2>/dev/null
import json, os, sys
try:
    data = json.load(open(os.path.expanduser("~/.firebase-publisher/projects.json")))
except Exception:
    sys.exit()
for p in data:
    if p.get("name") == sys.argv[1]:
        print("\n".join(p.get("flavors", []) if sys.argv[2] == "flavors" else p.get("firebaseApps", {})))
        break
PY
}

# Positional args typed so far (skips flags and their values), before the current word.
_fbpub_positionals() {
    local i=2 w
    while [ "$i" -lt "$COMP_CWORD" ]; do
        w="${COMP_WORDS[$i]}"
        case "$w" in
            --flavor|--type|--groups|--notes|--set|--app|--track|--key|--package) i=$((i + 2)); continue ;;
            --*) i=$((i + 1)); continue ;;
        esac
        printf '%s\n' "$w"
        i=$((i + 1))
    done
}

_fbpub() {
    local cur prev cmd
    cur="${COMP_WORDS[COMP_CWORD]}"
    prev="${COMP_WORDS[COMP_CWORD - 1]}"
    cmd="${COMP_WORDS[1]}"
    COMPREPLY=()

    # subcommand itself
    if [ "$COMP_CWORD" -eq 1 ]; then
        COMPREPLY=( $(compgen -W "gui list info add flavors app rename groups build distribute dist launch run tracks play help" -- "$cur") )
        return
    fi

    # values for flags that take an argument
    case "$prev" in
        --type)
            COMPREPLY=( $(compgen -W "debug release" -- "$cur") ); return ;;
        --flavor)
            local proj IFS=$'\n'
            proj="$(_fbpub_positionals | head -n1)"
            COMPREPLY=( $(compgen -W "$(_fbpub_flavors_for "$proj")" -- "$cur") ); return ;;
        --app)
            local proj IFS=$'\n'
            proj="$(_fbpub_positionals | head -n1)"
            COMPREPLY=( $(compgen -W "$(_fbpub_flavors_for "$proj" apps)" -- "$cur") ); return ;;
        --device)
            COMPREPLY=( $(compgen -W "$(adb devices 2>/dev/null | awk 'NR>1 && $2=="device" {print $1}')" -- "$cur") ); return ;;
        --track)
            COMPREPLY=( $(compgen -W "internal alpha beta production" -- "$cur") ); return ;;
        --key)
            COMPREPLY=( $(compgen -f -- "$cur") ); compopt -o filenames 2>/dev/null; return ;;
        --groups|--notes|--set|--package)
            return ;;  # free text — nothing to suggest
    esac

    case "$cmd" in
        add)
            COMPREPLY=( $(compgen -d -- "$cur") )
            compopt -o filenames 2>/dev/null
            return ;;
        app)
            local IFS=$'\n' n
            n="$(_fbpub_positionals | wc -l)"
            if [ "$n" -eq 0 ]; then COMPREPLY=( $(compgen -W "$(_fbpub_names)" -- "$cur") )
            elif [ "$n" -eq 1 ]; then
                COMPREPLY=( $(compgen -W "$(_fbpub_flavors_for "$(_fbpub_positionals | head -n1)" apps)" -- "$cur") )
            fi
            return ;;
        rename)
            local IFS=$'\n'
            [ -z "$(_fbpub_positionals)" ] && COMPREPLY=( $(compgen -W "$(_fbpub_names)" -- "$cur") )
            return ;;
        info|flavors|groups|build|distribute|dist|launch|run|tracks|play)
            local have IFS=$'\n'
            have="$(_fbpub_positionals | head -n1)"
            if [ -z "$have" ] && [[ "$cur" != --* ]]; then
                COMPREPLY=( $(compgen -W "$(_fbpub_names)" -- "$cur") )
            else
                local flags="--flavor --type"
                case "$cmd" in
                    distribute|dist) flags="$flags --app --groups --notes --no-build" ;;
                    groups) flags="--set" ;;
                    tracks) flags="--flavor --key --package" ;;
                    play) flags="--flavor --track --notes --draft --rollout --key --package" ;;
                    launch|run) flags="$flags --device --no-build" ;;
                esac
                COMPREPLY=( $(compgen -W "$flags" -- "$cur") )
            fi
            return ;;
    esac
}

complete -F _fbpub fbpub
