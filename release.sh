#!/bin/bash
# Build or verify release artifacts without modifying source versions or publishing implicitly.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
usage() {
  cat <<'EOF'
Usage: ./release.sh [ios] [android] [options]
  Default: both platforms; Android version comes from android/version.properties.
  --version X.Y.Z       Expected marketing version (required for iOS).
  --ios-build NUMBER    Explicit iOS build number (required for iOS).
  --android-build N     Assert current Android versionCode (optional).
  --output DIR          Artifact directory (default: build/releases/<version>-<timestamp>).
  --ios-export          Export a signed App Store IPA locally.
  --ios-upload          Upload an archive using the existing Xcode account; does NOT submit review.
  --allow-provisioning-updates  Permit Xcode to update signing/profiles using existing account.
  --verify-only         Validate existing artifacts instead of compiling or copying.
  --archive PATH        Existing iOS .xcarchive (requires --verify-only).
  --apk PATH            Existing Direct APK (default Gradle directRelease output; verify-only).
  --aab PATH            Existing Play AAB (default Gradle playRelease output; verify-only).
  --dry-run             Print operations, no builds/files/uploads.
  --help                Show this help.

Android uses JDK 21 and Gradle's configured release signing; no manual re-signing.
The script never commits, pushes, edits source versions or changes release notes; Android
website/update files are staged under OUTPUT/website/download, not deployed.
EOF
}
fail() { echo "Error: $*" >&2; exit 1; }
run() { printf '+ '; printf '%q ' "$@"; printf '\n'; [[ "$dry" == 1 ]] || "$@"; }
need_arg() { [[ $# -ge 2 && -n "$2" && "$2" != --* ]] || fail "Missing value for $1"; }
ios=0; android=0; dry=0; verify=0; export_mode=''; provisioning=0
version=''; ios_build=''; android_build=''; output=''; archive=''; apk=''; aab=''
while [[ $# -gt 0 ]]; do
 case "$1" in
  ios) ios=1; shift;; android) android=1; shift;;
  --version|--ios-build|--android-build|--output|--archive|--apk|--aab)
   need_arg "$@"; case "$1" in
    --version) version="$2";; --ios-build) ios_build="$2";; --android-build) android_build="$2";;
    --output) output="$2";; --archive) archive="$2";; --apk) apk="$2";; --aab) aab="$2";; esac; shift 2;;
  --ios-export|--ios-upload) [[ -z "$export_mode" ]] || fail 'Choose one iOS export mode'; export_mode="$1"; shift;;
  --verify-only) verify=1; shift;; --dry-run) dry=1; shift;;
  --allow-provisioning-updates) provisioning=1; shift;;
  --help|-h) usage; exit 0;; *) fail "Unknown option: $1";;
 esac
done
[[ $ios == 1 || $android == 1 ]] || { ios=1; android=1; }
[[ -z "$archive$apk$aab" || $verify == 1 ]] || fail 'Existing artifact paths are for --verify-only'
[[ $ios == 1 || -z "$ios_build$export_mode$archive" ]] || fail 'iOS options require ios'
[[ $android == 1 || -z "$android_build$apk$aab" ]] || fail 'Android options require android'
[[ $verify == 0 || -z "$export_mode" ]] || fail 'Verify-only never uploads or exports'
if [[ $android == 1 ]]; then
  props="$ROOT/android/version.properties"
  current_version=$(sed -n 's/^VERSION_NAME=//p' "$props" | tr -d '\r')
  current_code=$(sed -n 's/^VERSION_CODE=//p' "$props" | tr -d '\r')
  [[ "$current_version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ && "$current_code" =~ ^[1-9][0-9]*$ ]] || fail 'Malformed Android version.properties'
  [[ -z "$version" ]] && version="$current_version"
  [[ -z "$android_build" ]] && android_build="$current_code"
  [[ "$current_version" == "$version" && "$current_code" == "$android_build" ]] || fail 'Requested Android version must match android/version.properties; edit those two values before building'
fi
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || fail 'Specify --version X.Y.Z'
if [[ $ios == 1 ]]; then [[ "$ios_build" =~ ^[1-9][0-9]*$ ]] || fail 'Specify a new --ios-build positive integer'; fi
[[ -n "$output" ]] || output="$ROOT/build/releases/$version-$(date +%Y%m%d-%H%M%S)"
[[ "$output" = /* ]] || output="$PWD/$output"
[[ -n "$archive" ]] || archive="$output/Placelog.xcarchive"
[[ -n "$apk" ]] || apk="$ROOT/android/app/build/outputs/apk/direct/release/app-direct-release.apk"
[[ -n "$aab" ]] || aab="$ROOT/android/app/build/outputs/bundle/playRelease/app-play-release.aab"
# No accidental replacement of an existing output tree or other source changes.
if [[ $verify == 0 ]]; then
  [[ ! -e "$output" ]] || fail "Output already exists: $output (choose a new directory)"
  run mkdir -p "$output"
fi
printf 'Release plan: %s | iOS %s(%s) | Android %s(%s) | %s\n' "$version" "$ios" "${ios_build:--}" "$android" "${android_build:--}" "$output"
if [[ $ios == 1 ]]; then
  if [[ $verify == 0 ]]; then
    args=(-project "$ROOT/ios/Placelog.xcodeproj" -scheme Placelog -configuration Release -destination 'generic/platform=iOS' -archivePath "$archive" "MARKETING_VERSION=$version" "CURRENT_PROJECT_VERSION=$ios_build")
    [[ $provisioning == 0 ]] || args+=(-allowProvisioningUpdates)
    run xcodebuild "${args[@]}" archive
  fi
  run python3 "$ROOT/scripts/verify-release.py" ios "$archive" "$version" "$ios_build"
  run codesign --verify --deep --strict "$archive/Products/Applications/Placelog.app"
  if [[ -n "$export_mode" ]]; then
    destination=export; [[ "$export_mode" != --ios-upload ]] || destination=upload
    plist="$output/ExportOptions.plist"
    # Xcode can reuse existing account and automatic signing; no credentials are stored here.
    run python3 -c 'import plistlib,sys; plistlib.dump(dict(method="app-store-connect",destination=sys.argv[2],signingStyle="automatic",manageAppVersionAndBuildNumber=False,uploadSymbols=True,teamID="U2NEAJ73J2"),open(sys.argv[1],"wb"))' "$plist" "$destination"
    args=(-exportArchive -archivePath "$archive" -exportPath "$output/ios-export" -exportOptionsPlist "$plist")
    [[ $provisioning == 0 ]] || args+=(-allowProvisioningUpdates)
    run xcodebuild "${args[@]}"
  fi
fi
if [[ $android == 1 ]]; then
  if [[ $verify == 0 ]]; then
    if [[ $dry == 1 ]]; then
      echo "+ (cd android && JAVA_HOME=JDK21 ./gradlew :app:testDirectDebugUnitTest :app:assembleDirectRelease :app:bundlePlayRelease --no-configuration-cache --max-workers=2)"
    else
      jdk=$(/usr/libexec/java_home -v21)
      (cd "$ROOT/android" && JAVA_HOME="$jdk" ./gradlew :app:testDirectDebugUnitTest :app:assembleDirectRelease :app:bundlePlayRelease --no-configuration-cache --max-workers=2)
    fi
  fi
  run python3 "$ROOT/scripts/verify-release.py" android "$apk" "$aab" "$version" "$android_build" "$ROOT"
  if [[ $verify == 0 ]]; then
    run mkdir -p "$output/website/download"
    run cp "$apk" "$output/website/download/placelog.apk"
    run cp "$aab" "$output/placelog-play.aab"
    run python3 "$ROOT/scripts/verify-release.py" stage "$ROOT/download/update_android.json" "$output/website/download/update_android.json" "$version" "$android_build"
  fi
fi
[[ $dry == 0 ]] || echo 'Dry run complete: no files modified, no upload performed.'
echo 'Done. Review artifacts, store privacy declarations and existing notes before an explicit separate publication.'
