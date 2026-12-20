#!/usr/bin/env bash
set -eu
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
if [[ -z "$sdk" ]]; then
  echo "Set ANDROID_HOME to the Android SDK directory." >&2
  exit 1
fi
if command -v cygpath >/dev/null 2>&1; then
  sdk_fs=$(cygpath -u "$sdk")
else
  sdk_fs=$sdk
fi
missing=()
incomplete=()
check() {
  local marker="$1"
  local pkg="$2"
  local pkg_dir="${marker%/*}"
  if [[ -f "$sdk_fs/$marker" ]]; then
    return 0
  elif [[ -d "$sdk_fs/$pkg_dir" ]]; then
    incomplete+=("$pkg ($pkg_dir is missing ${marker##*/})")
    missing+=("$pkg")
  else
    missing+=("$pkg")
  fi
}
check platforms/android-37.1/android.jar 'platforms;android-37.1'
check ndk/29.0.14206865/source.properties 'ndk;29.0.14206865'
check cmake/3.22.1/source.properties 'cmake;3.22.1'
check build-tools/36.0.0/source.properties 'build-tools;36.0.0'
if (( ${#incomplete[@]} )); then
  printf 'Incomplete Android SDK installations detected:\n' >&2
  for item in "${incomplete[@]}"; do
    printf '  - %s\n' "$item" >&2
  done
  printf 'Remove the partial directory before reinstalling.\n' >&2
fi
if (( ${#missing[@]} )); then
  sdkmanager="$sdk_fs/cmdline-tools/latest/bin/sdkmanager"
  if [[ -x "$sdkmanager" || -f "$sdkmanager.bat" ]]; then
    printf 'Missing Android SDK packages. Install with:\n  "%s/cmdline-tools/latest/bin/sdkmanager"' "$sdk" >&2
  else
    printf 'Missing Android SDK packages (cmdline-tools;latest is also missing). Install cmdline-tools;latest or use Android Studio SDK Manager, then run:\n  "%s/cmdline-tools/latest/bin/sdkmanager"' "$sdk" >&2
  fi
  printf ' "%s"' "${missing[@]}" >&2
  printf '\n' >&2
  exit 1
fi
