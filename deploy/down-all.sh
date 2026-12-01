#!/bin/sh
set -eu

if [ "${HOME-}" != /home/studs/s409659 ] || [ "$(id -gn)" != studs ]; then
    printf 'Запускайте скрипт в аккаунте s409659.\n' >&2
    exit 1
fi

export JAVA_HOME=/usr/local/openjdk21 AS_JAVA=/usr/local/openjdk21
export JAVA_TOOL_OPTIONS='-Xmx256m -XX:ActiveProcessorCount=2'
export AS_EXTRA_JAVA_OPTS="${AS_EXTRA_JAVA_OPTS:+$AS_EXTRA_JAVA_OPTS }-Xms16m -Xmx96m -XX:+UseSerialGC -XX:CompressedClassSpaceSize=64m -XX:ReservedCodeCacheSize=48m"
unset _JAVA_OPTIONS

asadmin="$HOME/payara7/bin/asadmin"
if ! status=$("$asadmin" list-domains 2>&1); then
    printf '%s\n' "$status" >&2
    exit 1
fi
if printf '%s\n' "$status" | grep -Fqx 'movie-service running'; then
    if ! stopped=$("$asadmin" stop-domain movie-service 2>&1); then
        printf '%s\n' "$stopped" >&2
        exit 1
    fi
fi

consul_uid=$(id -u)
consul_command="$HOME/consul/consul agent -config-file=$HOME/consul/consul[.]hcl"
pkill -TERM -u "$consul_uid" -fx "$consul_command" || [ "$?" -eq 1 ]

for attempt in 1 2 3 4 5 6 7 8 9 10; do
    if pgrep -u "$consul_uid" -fx "$consul_command" >/dev/null; then
        sleep 1
    else
        [ "$?" -eq 1 ] || exit 1
        printf 'Остановлено: Movie на 25081 и Consul на 28500.\n'
        exit 0
    fi
done

printf 'Consul не завершился после SIGTERM.\n' >&2
exit 1
