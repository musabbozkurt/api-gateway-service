#!/bin/bash
# Shared by the build scripts. Source it: `source "$(dirname "$0")/maven-env.sh"`
#  - selects Java 26 (the modules compile with release 26; an older JAVA_HOME fails with "release version 26 not supported")
#  - silences JDK native-access / Unsafe / final-field warnings printed by the Maven wrapper itself

use_java_26() {
  if [ -f "$HOME/.sdkman/bin/sdkman-init.sh" ]; then
    source "$HOME/.sdkman/bin/sdkman-init.sh"
    sdk use java 26.0.0-open 2>/dev/null && return
  fi

  if [ -n "$JAVA_HOME" ] && "$JAVA_HOME/bin/java" -version 2>&1 | grep -q '"26'; then
    return
  fi

  local jh
  if command -v /usr/libexec/java_home &>/dev/null; then
    jh=$(/usr/libexec/java_home -v 26 2>/dev/null)
    if [ -n "$jh" ] && [ -d "$jh" ]; then
      export JAVA_HOME="$jh"
      return
    fi
  fi

  for candidate in \
    "/usr/lib/jvm/java-26"* \
    "/usr/lib/jvm/jdk-26"* \
    "/c/Program Files/Java/jdk-26"* \
    "/c/Program Files/Eclipse Adoptium/jdk-26"*; do
    if [ -d "$candidate" ]; then
      export JAVA_HOME="$candidate"
      return
    fi
  done

  if java -version 2>&1 | grep -q '"26'; then
    return
  fi

  echo "Java 26 not found. Please install it or set JAVA_HOME." >&2
  exit 1
}

use_java_26

export MAVEN_OPTS="--enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow --enable-final-field-mutation=ALL-UNNAMED ${MAVEN_OPTS}"

# Batch mode + no download progress; drops the ~100 "Property ... Leaving unchanged" lines of versions-maven-plugin
mvn_quiet() {
  set -o pipefail
  ./mvnw -B -ntp "$@" 2>&1 | grep -v 'Leaving unchanged as'
}
