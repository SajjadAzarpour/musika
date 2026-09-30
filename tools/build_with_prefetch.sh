#!/bin/bash
# Iterate: build -> prefetch any missing artifact into our local Maven mirror -> rebuild.
# Gradle runs with -PlocalMirror pointing at F:/Musica/local-maven-repo (see
# ~/.gradle/init.d/offline-mirror.gradle), so filling that directory fixes the build.
cd "$(dirname "$0")/../android" || exit 1
export JAVA_HOME="/c/Program Files/Eclipse Adoptium/jdk-17.0.17.10-hotspot"
export PATH="$JAVA_HOME/bin:$PATH"
LOG="F:/Musica/build_loop.log"
UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/126.0 Safari/537.36"
MIRROR="F:/Musica/local-maven-repo"

valid_download() { # $1 = file, $2 = relative path
  [ -s "$1" ] || return 1
  case "$2" in
    *.aar|*.jar) python -c "import zipfile,sys; zipfile.ZipFile(sys.argv[1]).testzip()" "$1" 2>/dev/null || return 1 ;;
  esac
  return 0
}

fetch_one() { # $1 = relative path inside the mirror
  local rel="$1" f host
  f="$MIRROR/$rel"
  [ -f "$f" ] && return 0
  mkdir -p "$(dirname "$f")"
  # dl.google.com first, then maven.google.com (needs -L: it 301s), then Aliyun
  # (mirrors google), then Maven Central, then Aliyun's central mirror.
  for host in "https://dl.google.com/dl/android/maven2" "https://maven.google.com" "https://maven.aliyun.com/repository/google" "https://repo.maven.apache.org/maven2" "https://maven.aliyun.com/repository/public"; do
    curl -sfL --retry 5 --retry-all-errors --retry-delay 2 -A "$UA" --max-time 900 -o "$f" "$host/$rel" || { rm -f "$f"; continue; }
    if valid_download "$f" "$rel"; then return 0; fi
    rm -f "$f"
  done
  return 1
}

for i in $(seq 1 40); do
  echo "=== attempt $i: $* ==="
  ./gradlew --no-daemon -PlocalMirror="$MIRROR" -Pmusika.depsMirror=true "$@" 2>&1 | tee "$LOG" | tail -3
  if grep -q "BUILD SUCCESSFUL" "$LOG"; then echo "=== SUCCESS on attempt $i ==="; exit 0; fi

  found=0
  grep -oE "file:F:/Musica/local-maven-repo/[^ )]+|file:/F:/Musica/local-maven-repo/[^ )]+" "$LOG" | sort -u | while read -r p; do
    rel="${p#file:/F:/Musica/local-maven-repo/}"; rel="${rel#file:F:/Musica/local-maven-repo/}"
    if fetch_one "$rel"; then echo "prefetched $rel"; else echo "  prefetch failed: $rel"; fi
  done | grep -q prefetch && found=1

  grep -oE "http://127\.0\.0\.1:8899/[^ '\"]+" "$LOG" | sort -u | while read -r u; do
    rel="${u#http://127.0.0.1:8899/}"; rel="${rel#*/}"
    if fetch_one "$rel"; then echo "prefetched $rel"; else echo "  prefetch failed: $rel"; fi
  done | grep -q prefetch && found=1

  if [ "$found" = "0" ]; then echo "=== no missing-artifact URLs; stopping (build error) ==="; exit 2; fi
done
echo "=== giving up ==="
exit 3
