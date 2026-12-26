#!/usr/bin/env bash
# Pilote les sessions `claude --remote-control` (une session tmux par projet).
# Usage : session.sh start|restart|stop <dossier-projet>   |   session.sh service
DEV=/mnt/c/Users/Niafrond/dev
ICI="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

if [ "${1:-}" = service ]; then
  # Le service web (relancé tout seul s'il plante), dans la session tmux « launcher ».
  tmux has-session -t "=launcher" 2>/dev/null && exit 0
  exec tmux new-session -d -s launcher -c "$ICI" "bash -lc 'while true; do node server.mjs; sleep 3; done'"
fi

action="${1:?action}"; p="${2:?projet}"
case "$p" in niafrond.github.io|mon-traiteur|mon-materiel|mon-local) ;; *) echo "projet inconnu" >&2; exit 2;; esac
n="${p//./_}"

demarrer() {
  tmux has-session -t "=$n" 2>/dev/null && return 0
  tmux new-session -d -s "$n" -c "$DEV/$p" "bash -lc 'claude --remote-control \"PC $p\"; exec bash'"
}
case "$action" in
  start)   demarrer ;;
  stop)    tmux kill-session -t "=$n" 2>/dev/null; true ;;
  restart) tmux kill-session -t "=$n" 2>/dev/null; sleep 1; demarrer ;;
  *) echo "action inconnue" >&2; exit 2 ;;
esac
