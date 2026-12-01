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

consul_url=http://127.0.0.1:28500/v1/status/leader
if ! curl -fs --max-time 3 -o /dev/null "$consul_url"; then
    nohup env GOMAXPROCS=2 SSL_CERT_FILE="$HOME/public_html/soa/movie-service.crt" \
        "$HOME/consul/consul" agent -config-file="$HOME/consul/consul.hcl" \
        >> "$HOME/consul/consul.log" 2>&1 </dev/null &
fi

leader=
for attempt in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15; do
    leader=$(curl -fsS --max-time 3 "$consul_url" 2>/dev/null || :)
    if [ -n "$leader" ] && [ "$leader" != '""' ]; then
        break
    fi
    sleep 2
done
if [ -z "$leader" ] || [ "$leader" = '""' ]; then
    printf 'Consul не готов. См. %s/consul/consul.log\n' "$HOME" >&2
    exit 1
fi

asadmin="$HOME/payara7/bin/asadmin"
if ! status=$("$asadmin" list-domains 2>&1); then
    printf '%s\n' "$status" >&2
    exit 1
fi
if ! printf '%s\n' "$status" | grep -Fqx 'movie-service running'; then
    if ! startup=$("$asadmin" start-domain movie-service 2>&1); then
        printf '%s\n' "$startup" >&2
        exit 1
    fi
fi

printf 'Успешно запущено: Movie на 25081, Consul на 28500.\n'
