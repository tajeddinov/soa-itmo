#!/bin/sh
set -eu

test "$HOME" = /home/studs/s409909
"$HOME/run-all.sh" stop
echo 'Остановлено: оба экземпляра Oscar и HAProxy.'
