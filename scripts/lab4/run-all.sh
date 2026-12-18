#!/bin/sh
set -eu

case "$HOME" in
    /home/teachers/t409659) lock="$HOME/.movie-soap.lock" ;;
    /home/studs/s409909) lock="$HOME/mule/deploy.lock" ;;
    *) echo 'Неизвестный аккаунт Helios' >&2; exit 1 ;;
esac
if [ "$#" -eq 0 ]; then
    exec lockf -k -t 0 "$lock" sh "$HOME/run-all.sh" locked
fi

if [ "$HOME" = /home/teachers/t409659 ]; then
    export JAVA_HOME=/usr/local/openjdk21 AS_JAVA=/usr/local/openjdk21
    export JAVA_TOOL_OPTIONS='-Xmx192m -XX:ActiveProcessorCount=1 -XX:+UseSerialGC'
    domain="$HOME/payara7/glassfish/domains/movie-soap"
    if ! pgrep -U "$(id -u)" -f "^/[^ ]*/java .*Dcom.sun.aas.instanceRoot=$domain( |$)" >/dev/null; then
        if ! output=$("$HOME/payara7/bin/asadmin" start-domain movie-soap 2>&1); then
            echo "$output" >&2
            exit 1
        fi
    fi
    for attempt in $(seq 1 45); do
        if curl -fs --max-time 5 --cacert "$domain/config/movie-soap.crt" \
            -o /dev/null 'https://localhost:24381/MovieService?wsdl' \
            -o /dev/null 'https://localhost:24381/rest/movies?size=1' \
            -X GET --fail-early &&
            curl -fs --max-time 5 --cacert "$domain/config/movie-soap.crt" \
                -X OPTIONS -o /dev/null https://localhost:24381/awards/oscar/movies/reward-r; then
            echo 'Успешно запущено: Movie SOAP, REST Adapter и Oscar на 24381.'
            exit 0
        fi
        sleep 2
    done
    echo "Payara не готова. См. $domain/logs/server.log" >&2
else
    cd "$HOME/mule"
    if ! screen -ls | grep -Eq '[0-9]+[.]soa-mule[[:space:]]' &&
        ! pgrep -U "$(id -u)" -f "^/[^ ]*/java .*Dmule.home=$HOME/mule .*MuleContainerBootstrap" >/dev/null; then
        screen -c /dev/null -dmS soa-mule "$HOME/mule/bin/helios"
    fi
    for attempt in $(seq 1 60); do
        if curl -fs --max-time 4 --cacert conf/mule.crt -o /dev/null https://localhost:24281/movies/genres; then
            echo 'Успешно запущено: Mule ESB на 24281, Movie SOAP отвечает.'
            exit 0
        fi
        sleep 1
    done
    echo 'Проверьте запуск Payara на se и ~/mule/logs/movie-mule.log.' >&2
fi
exit 1
