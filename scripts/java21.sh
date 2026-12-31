# Source from a bash shell. Never modify the user's global Java selection.
use_java21() {
  local candidate
  for candidate in "${JAVA_HOME:-}" "$HOME"/.sdkman/candidates/java/21*; do
    if [[ -f "$candidate/release" ]] && grep -q '^JAVA_VERSION="21\.' "$candidate/release"; then
      export JAVA_HOME="$candidate" PATH="$candidate/bin:$PATH"
      return
    fi
  done
  if [[ "$(uname)" == Darwin ]]; then
    JAVA_HOME="$(/usr/libexec/java_home -F -v 21)" || return 1
    export JAVA_HOME PATH="$JAVA_HOME/bin:$PATH"
  fi
  java -version 2>&1 | grep -q 'version "21\.'
}
use_java21 || { echo "Velg JDK 21 i JAVA_HOME." >&2; return 1; }
