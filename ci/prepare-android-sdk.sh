#!/usr/bin/env bash
# Use the SDK installed on GitHub-hosted Ubuntu; do not install the retired tools package.
set -euo pipefail

sdk=""
for candidate in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" /usr/local/lib/android/sdk; do
  if [[ -n "$candidate" && -d "$candidate" ]]; then
    sdk="$(cd "$candidate" && pwd -P)"
    break
  fi
done
[[ -n "$sdk" ]] || { echo "::error::Hosted Android SDK directory not found"; exit 1; }
export ANDROID_HOME="$sdk" ANDROID_SDK_ROOT="$sdk"
printf 'ANDROID_HOME=%s\nANDROID_SDK_ROOT=%s\n' "$sdk" "$sdk" >> "${GITHUB_ENV:?}"
printf 'SDK root: %s\n' "$sdk"

platform_ready() {
  [[ -s "$sdk/platforms/android-36/android.jar" ]]
}
build_tools_ready() {
  local dir="$sdk/build-tools/36.0.0"
  [[ -x "$dir/apksigner" && -x "$dir/aapt2" && -x "$dir/aapt" && -x "$dir/zipalign" && -x "$dir/d8" ]]
}
packages=()
platform_ready || packages+=('platforms;android-36')
build_tools_ready || packages+=('build-tools;36.0.0')

if (( ${#packages[@]} )); then
  manager="$sdk/cmdline-tools/latest/bin/sdkmanager"
  if [[ ! -x "$manager" ]]; then
    manager=""
    while IFS= read -r candidate; do
      if [[ -x "$candidate" ]]; then manager="$candidate"; break; fi
    done < <(find "$sdk/cmdline-tools" -mindepth 3 -maxdepth 3 -name sdkmanager -type f 2>/dev/null | sort -Vr)
  fi
  [[ -n "$manager" && -x "$manager" ]] || { echo "::error::SDK packages missing and no hosted sdkmanager found"; exit 1; }
  printf 'SDK manager: %s\n' "$manager"
  printf '%s\n' "${packages[@]}"
  (set +o pipefail; yes | "$manager" --sdk_root="$sdk" --licenses >/dev/null)
  "$manager" --sdk_root="$sdk" --install "${packages[@]}"
else
  echo 'Reusing hosted Android SDK platform 36 and build-tools 36.0.0.'
fi

platform_ready || { echo "::error::Android platform 36 incomplete"; exit 1; }
build_tools_ready || { echo "::error::Android build-tools 36.0.0 incomplete"; exit 1; }
printf '%s\n' "$sdk/build-tools/36.0.0" >> "${GITHUB_PATH:?}"
if [[ -d "$sdk/platform-tools" ]]; then
  printf '%s\n' "$sdk/platform-tools" >> "$GITHUB_PATH"
fi
echo 'Android SDK validation passed.'
