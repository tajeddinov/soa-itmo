#!/bin/sh
set -eu

test "$HOME" = /home/studs/s409909
umask 077
session=soa-oscar
proxy="$HOME/haproxy"
tls="$HOME/tls"

session_running() {
    screen -ls | awk '$1 ~ /^[0-9]+[.]soa-oscar$/ {found=1} END {exit !found}'
}

start_stack() {
    if ! session_running; then
        if sockstat -4l -p 25281,25381,25481 | grep -q '127\.0\.0\.1:'; then
            printf 'Oscar or HAProxy port is already in use\n' >&2
            return 1
        fi
        screen -c /dev/null -dmS "$session" "$HOME/run-all.sh" foreground || return 1
    fi

    for attempt in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20; do
        if printf 'show stat\n' | nc -U -w 2 "$proxy/haproxy.sock" 2>/dev/null |
            awk -F, '$1=="oscar_instances" && ($2=="oscar1" || $2=="oscar2") && $18=="UP" {up++} END {exit !(up==2)}'; then
            echo 'Успешно запущено: Oscar на 25281 и 25381, HAProxy на 25481.'
            return 0
        fi
        session_running || break
        sleep 2
    done
    printf 'Oscar did not become ready. Console: screen -r %s\n' "$session" >&2
    return 1
}

stop_stack() {
    if ! session_running; then
        return 0
    fi

    screen -S "$session" -X stuff "$(printf '\003')" || return 1
    for attempt in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15; do
        session_running || return 0
        sleep 2
    done
    printf 'Oscar session did not stop\n' >&2
    return 1
}

start_instance() {
    /usr/local/openjdk21/bin/java -Xms32m -Xmx160m -XX:+UseSerialGC -XX:ActiveProcessorCount=1 \
        -XX:CompressedClassSpaceSize=48m -XX:ReservedCodeCacheSize=48m \
        "-Djavax.net.ssl.trustStore=$tls/movie-trust.p12" -Djavax.net.ssl.trustStorePassword=changeit \
        -jar "$HOME/oscar-service.jar" --server.address=127.0.0.1 "--server.port=$1" \
        "--server.ssl.key-store=file:$tls/oscar-service.p12" --server.ssl.key-store-type=PKCS12 \
        --server.tomcat.threads.min-spare=2 --server.tomcat.threads.max=16 &
    children="$children $!"
}

run_foreground() {
    test -r "$HOME/oscar-service.jar"
    SERVER_SSL_KEY_STORE_PASSWORD=$(cat "$tls/password")
    export SERVER_SSL_KEY_STORE_PASSWORD

    children=
    trap 'if [ -n "$children" ]; then kill -TERM $children 2>/dev/null || :; wait; fi' EXIT
    trap 'exit 0' INT TERM HUP
    start_instance 25281
    start_instance 25381
    "$proxy/haproxy" -db -f "$proxy/haproxy.cfg" &
    children="$children $!"
    wait
}

action=${1:-start}
case "$action" in
    start|stop)
        if [ "${OSCAR_DEPLOY_LOCKED:-0}" != 1 ]; then
            exec lockf -k -t 0 "$HOME/deploy.lock" env OSCAR_DEPLOY_LOCKED=1 "$HOME/run-all.sh" "$action"
        fi
        if [ "$action" = start ]; then start_stack; else stop_stack; fi
        ;;
    foreground) run_foreground ;;
    *) printf 'Usage: %s [start|stop]\n' "$0" >&2; exit 1 ;;
esac
