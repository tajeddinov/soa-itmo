#!/bin/sh
set -eu

archive=$1
domain=$2
port=$3
helios=se-s
remote_dir=$(ssh "$helios" 'test "$HOME" = /home/studs/s409659 &&
    umask 077 && mktemp -d "$HOME/soa-deploy.XXXXXXXX"')
remote_archive="$remote_dir/${archive##*/}"

cleanup() {
    ssh "$helios" "rm -f '$remote_archive' && rmdir '$remote_dir'"
}
trap cleanup EXIT
scp "$archive" "$helios:$remote_archive"

ssh "$helios" bash -s -- "$domain" "$port" "$remote_archive" <<'REMOTE'
set -eu -o pipefail
test "$HOME" = /home/studs/s409659
domain=$1
port=$2
archive=$3
asadmin="$HOME/payara7/bin/asadmin"
export JAVA_TOOL_OPTIONS='-Xmx256m -XX:ActiveProcessorCount=2'
export AS_EXTRA_JAVA_OPTS="${AS_EXTRA_JAVA_OPTS:+$AS_EXTRA_JAVA_OPTS }-Xms16m -Xmx96m -XX:ActiveProcessorCount=1 -XX:+UseSerialGC -XX:CompressedClassSpaceSize=64m -XX:ReservedCodeCacheSize=48m"

if ! status=$("$asadmin" list-domains 2>&1); then
    printf '%s\n' "$status" >&2
    exit 1
fi
if ! printf '%s\n' "$status" | grep -Fqx "$domain running"; then
    "$asadmin" start-domain "$domain"
fi

if [ "$domain" = movie-service ]; then
    "$asadmin" --port "$port" get 'configs.config.server-config.iiop-service.iiop-listener.*.address' |
        awk -F= '/[.]address=/ { count++; if ($2 != "127.0.0.1") invalid = 1 }
            END { if (count != 3 || invalid) {
                print "Bind all three Movie IIOP listeners to 127.0.0.1 before deploying the EAR"
                exit 1
            } }'
    "$asadmin" --port "$port" set-monitoring-level --module=ejb-container --level=HIGH --target=server
fi

"$asadmin" --port "$port" deploy --force=true --name "$domain" "$archive"
REMOTE
