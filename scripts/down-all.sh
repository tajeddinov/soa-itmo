#!/bin/sh
set -eu
ssh se-schmunk 'sh ~/down-all.sh'
ssh se 'sh ~/down-all.sh'
