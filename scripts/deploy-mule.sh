#!/bin/sh
set -eu

mvn -B clean package -Dapp.runtime=4.9.0 -DskipTests
set -- target/*-mule-application.jar
if [ "$#" -ne 1 ] || [ ! -f "$1" ]; then
    echo 'Ожидался один Mule Application JAR в target/' >&2
    exit 1
fi

stage=$(ssh se-schmunk 'cd ~/mule && test -d apps && mktemp -d .deploy.XXXXXXXX')
trap 'ssh se-schmunk "cd ~/mule && rm -f $stage/movie-mule.jar $stage/started && rmdir $stage"' EXIT
scp "$1" "se-schmunk:mule/$stage/movie-mule.jar"

ssh se-schmunk sh -s -- "$stage" <<'REMOTE'
set -eu
cd ~/mule
lockf -k -t 0 deploy.lock sh -eu -s -- "$1" <<'LOCKED'
stage=$1
# Mule watches apps/ and must only see a complete archive.
touch "$stage/started"
mv "$stage/movie-mule.jar" apps/movie-mule.jar
if ! screen -ls | grep -Eq '[0-9]+[.]soa-mule[[:space:]]' &&
    ! pgrep -U "$(id -u)" -f "Dmule.home=$HOME/mule .*MuleContainerBootstrap" >/dev/null; then
    screen -c /dev/null -dmS soa-mule "$HOME/mule/bin/helios"
fi

for attempt in $(seq 1 60); do
    if [ apps/movie-mule-anchor.txt -nt "$stage/started" ] &&
        curl -fs --max-time 4 --cacert conf/mule.crt -o /dev/null https://localhost:24281/movies/genres; then
        echo 'movie-mule развёрнут на se-schmunk, HTTPS 24281.'
        exit 0
    fi
    sleep 1
done
echo 'Mule не подтвердил деплой. Проверьте ~/mule/logs/helios.log и movie-mule.log.' >&2
exit 1
LOCKED
REMOTE
