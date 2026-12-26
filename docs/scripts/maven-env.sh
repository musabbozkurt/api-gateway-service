#!/bin/bash
# Shared by the build scripts. Source it: `source "$(dirname "$0")/maven-env.sh"`
#  - selects the Java version from the repo-root .java-version file (single source of truth for Java; an older JAVA_HOME fails with "release version N not supported")
#  - silences JDK native-access / Unsafe / final-field warnings printed by the Maven wrapper itself

JAVA_VERSION="$(tr -d '[:space:]' < "$(dirname "${BASH_SOURCE[0]}")/../../.java-version")"
export JAVA_VERSION

use_java() {
  if [ -f "$HOME/.sdkman/bin/sdkman-init.sh" ]; then
    source "$HOME/.sdkman/bin/sdkman-init.sh"
    sdk use java "${JAVA_VERSION}.0.0-open" >/dev/null 2>&1 && return
  fi

  if [ -n "$JAVA_HOME" ] && "$JAVA_HOME/bin/java" -version 2>&1 | grep -q "\"${JAVA_VERSION}"; then
    return
  fi

  local jh
  if command -v /usr/libexec/java_home &>/dev/null; then
    jh=$(/usr/libexec/java_home -v "$JAVA_VERSION" 2>/dev/null)
    if [ -n "$jh" ] && [ -d "$jh" ]; then
      export JAVA_HOME="$jh"
      return
    fi
  fi

  for candidate in \
    "/usr/lib/jvm/java-${JAVA_VERSION}"* \
    "/usr/lib/jvm/jdk-${JAVA_VERSION}"* \
    "/c/Program Files/Java/jdk-${JAVA_VERSION}"* \
    "/c/Program Files/Eclipse Adoptium/jdk-${JAVA_VERSION}"*; do
    if [ -d "$candidate" ]; then
      export JAVA_HOME="$candidate"
      return
    fi
  done

  if java -version 2>&1 | grep -q "\"${JAVA_VERSION}"; then
    return
  fi

  echo "Java ${JAVA_VERSION} not found. Please install it or set JAVA_HOME." >&2
  exit 1
}

use_java

export MAVEN_OPTS="--enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow --enable-final-field-mutation=ALL-UNNAMED ${MAVEN_OPTS}"

# Batch mode + no download progress; drops the ~100 "Property ... Leaving unchanged" lines of versions-maven-plugin
mvn_quiet() {
  set -o pipefail
  ./mvnw -B -ntp "$@" 2>&1 | grep -v 'Leaving unchanged as'
}
