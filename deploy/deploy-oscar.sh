#!/bin/sh
set -eu

archive=$1
deploy_dir=$(dirname "$0")
remote_dir=$(ssh se-schmunk 'test "$HOME" = /home/studs/s409909 &&
    umask 077 && mktemp -d "$HOME/.oscar-deploy.XXXXXXXX"')

cleanup() {
    ssh se-schmunk "rm -f '$remote_dir/oscar-service.jar' '$remote_dir/previous.jar' '$remote_dir/run-all.sh' '$remote_dir/down-all.sh' '$remote_dir/haproxy.cfg' && rmdir '$remote_dir'"
}
trap cleanup EXIT
scp "$archive" "$deploy_dir/oscar/run-all.sh" "$deploy_dir/oscar/down-all.sh" \
    "$deploy_dir/haproxy.cfg" "se-schmunk:$remote_dir/"

ssh se-schmunk sh -s -- "$remote_dir" <<'REMOTE'
set -eu
test "$HOME" = /home/studs/s409909
runtime="$HOME"
lockf -k -t 0 "$runtime/deploy.lock" sh -eu -c '
    runtime=$1
    stage=$2
    export OSCAR_DEPLOY_LOCKED=1
    "$runtime/haproxy/haproxy" -c -q -f "$stage/haproxy.cfg"
    install -m 700 "$stage/run-all.sh" "$runtime/run-all.sh"
    install -m 700 "$stage/down-all.sh" "$runtime/down-all.sh"
    "$runtime/run-all.sh" stop
    if [ -f "$runtime/oscar-service.jar" ]; then
        cp -p "$runtime/oscar-service.jar" "$stage/previous.jar"
    fi
    install -m 600 "$stage/haproxy.cfg" "$runtime/haproxy/haproxy.cfg"
    mv -f "$stage/oscar-service.jar" "$runtime/oscar-service.jar"
    if ! "$runtime/run-all.sh" start; then
        "$runtime/run-all.sh" stop
        if [ -f "$stage/previous.jar" ]; then
            mv -f "$stage/previous.jar" "$runtime/oscar-service.jar"
            "$runtime/run-all.sh" start
        fi
        exit 1
    fi
' sh "$runtime" "$1"
REMOTE
