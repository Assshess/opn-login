#!/usr/bin/env sh
# Lanza (o reutiliza) la sesión tmux "opn" con el watcher de login OPN.
# Funciona en Termux (Android) y en Linux.
#   sh start_tmux.sh          inicia y se adjunta (la primera vez pedirá usuario/clave)
#   tmux attach -t opn        volver a ver la salida   (Ctrl-b d para salir sin detenerlo)
#   tmux kill-session -t opn  detener
DIR=$(cd "$(dirname "$0")" && pwd)
SESSION=opn

# En Android evita que el sistema suspenda/mate Termux con la pantalla apagada
command -v termux-wake-lock >/dev/null 2>&1 && termux-wake-lock

if ! tmux has-session -t "$SESSION" 2>/dev/null; then
    tmux new-session -d -s "$SESSION" -c "$DIR" "python3 -I '$DIR/opn_login.py' --watch $*; echo; echo 'Watcher terminó. Enter para cerrar.'; read _"
fi
[ -t 1 ] && exec tmux attach -t "$SESSION"
echo "Sesión tmux '$SESSION' en ejecución (tmux attach -t $SESSION)"
