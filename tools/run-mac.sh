#!/bin/sh
set -eu
cd "$(dirname "$0")/.."

if jdk=$(/usr/libexec/java_home -F -v 21 2>/dev/null); then
    export JAVA_HOME="$jdk"
fi

program=$1
shift
case "$program" in
    game|client) module=client ;;
    server) module=server ;;
    *) exit 2 ;;
esac

./gradlew -q --console=plain ":${module}:installDist"
exec sh "$module/build/install/$module/bin/$program" "$@"
