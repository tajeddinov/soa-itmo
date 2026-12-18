#!/bin/sh
set -eu

case "$HOME" in
    /home/teachers/t409659)
        lock="$HOME/.movie-soap.lock"
        pattern="^/[^ ]*/java .*Dcom.sun.aas.instanceRoot=$HOME/payara7/glassfish/domains/movie-soap( |$)"
        services='Movie SOAP, REST Adapter и Oscar'
        ;;
    /home/studs/s409909)
        lock="$HOME/mule/deploy.lock"
        pattern="^/[^ ]*/java .*Dmule.home=$HOME/mule .*MuleContainerBootstrap"
        services='Mule ESB'
        ;;
    *) echo 'Неизвестный аккаунт Helios' >&2; exit 1 ;;
esac
if [ "$#" -eq 0 ]; then
    exec lockf -k -t 0 "$lock" sh "$HOME/down-all.sh" locked
fi

uid=$(id -u)
pid=$(pgrep -U "$uid" -f "$pattern" || :)
case "$pid" in
    '') echo "Уже остановлено: $services."; exit 0 ;;
    *[!0-9]*) echo "Найдено несколько процессов: $services" >&2; exit 1 ;;
esac

if [ "$HOME" = /home/teachers/t409659 ]; then
    export JAVA_HOME=/usr/local/openjdk21 AS_JAVA=/usr/local/openjdk21
    export JAVA_TOOL_OPTIONS='-Xmx192m -XX:ActiveProcessorCount=1 -XX:+UseSerialGC'
    if ! output=$("$HOME/payara7/bin/asadmin" stop-domain movie-soap 2>&1); then
        echo "$output" >&2
        exit 1
    fi
else
    kill -TERM "$pid"
fi
for attempt in $(seq 1 60); do
    if ! pgrep -U "$uid" -f "$pattern" >/dev/null; then
        echo "Остановлено: $services."
        exit 0
    fi
    sleep 1
done
echo "Не удалось дождаться остановки: $services" >&2
exit 1
