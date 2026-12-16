#!/usr/bin/env bash
# Fails unless every LOAD segment of every .so under the given paths is aligned
# to at least 16 KB. Accepts directories, .so files, and .apk/.aar/.aab files.
# Set READELF to use the NDK's llvm-readelf.
set -euo pipefail
READELF=${READELF:-readelf}
[ $# -gt 0 ] || { echo "usage: $0 <dir|so|apk|aar|aab>..." >&2; exit 2; }
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
n=0; bad=0; i=0
for arg in "$@"; do
  case "$arg" in
    *.apk|*.aar|*.aab) i=$((i+1)); unzip -q "$arg" '*.so' -d "$tmp/$i"; root="$tmp/$i" ;;
    *) root="$arg" ;;
  esac
  [ -e "$root" ] || { echo "not found: $arg" >&2; exit 2; }
  while IFS= read -r -d '' so; do
    n=$((n+1))
    aligns=$("$READELF" -lW "$so" | awk '$1=="LOAD"{print $NF}')
    [ -n "$aligns" ] || { echo "FAIL (no LOAD segments) $so"; bad=1; continue; }
    ok=OK
    for a in $aligns; do (( a >= 16384 )) || ok=FAIL; done
    [ "$ok" = OK ] || bad=1
    echo "$ok $(echo $aligns | tr ' ' ',') ${so#"$tmp"/}"
  done < <(find "$root" -type f -name '*.so' -print0)
done
[ "$n" -gt 0 ] || { echo "no .so files found" >&2; exit 2; }
echo "checked $n file(s)"
exit $bad
