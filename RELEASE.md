# 地方客 / Placelog release workflow

This repository has two native platforms. `release.sh` follows the mobile release convention of selecting a platform, checking a version, building serially and reporting the actual release artifacts. No source versions, store metadata or previous release notes are silently edited, and no Git commits, website deploys, Play uploads or review submissions happen automatically.

Run with `--help` and `--dry-run` first. Examples (replace version/build values with the upcoming version; do not reuse an already uploaded store build):

```sh
# iOS/iPadOS/watchOS archive, using the explicit marketing and build numbers.
./release.sh ios --version 1.0.6 --ios-build 6 --dry-run
./release.sh ios --version 1.0.6 --ios-build 6

# Optional export or upload with the signed-in Xcode account, not App Review.
./release.sh ios --version 1.0.6 --ios-build 6 --ios-upload --allow-provisioning-updates
# Use --ios-export instead of --ios-upload for a local App Store IPA.

# Android: edit just VERSION_NAME and VERSION_CODE in android/version.properties first.
./release.sh android --version 1.0.6 --android-build 53 --dry-run
./release.sh android --version 1.0.6 --android-build 53
# Or ./release_android.sh --version 1.0.6 --android-build 53

# Both (once the Android values have been set), built sequentially, not concurrently.
./release.sh ios android --version 1.0.6 --ios-build 6 --android-build 53
```

`--output /absolute/path` chooses a new output directory, otherwise `build/releases/<version>-<timestamp>` is ignored by Git. The script refuses to overwrite existing output. For iOS `MARKETING_VERSION` and `CURRENT_PROJECT_VERSION` are build-time overrides for all four targets, preserving the project's source settings. Android reads the existing Gradle version file and refuses mismatched expected values. Credentials remain in the existing Xcode account/post provisioning and ignored Android `local.properties`/keystore; no credential values are copied or echoed by this script. Xcode provisioning updates require the explicit flag. The Android release workflow uses JDK 21 and Gradle's existing release signing, runs unit tests, then creates the Direct APK and Play AAB. Both artifacts must match the established certificate fingerprint, package and version; the iOS archive must contain the four expected signed targets. A mismatch stops immediately rather than falling back to a different key or uploading an unverified artifact.

Existing artifacts can be verified without running a build:

```sh
./release.sh ios --version 1.0.6 --ios-build 5 --verify-only --archive /path/to/Placelog.xcarchive
./release.sh android --version 1.0.6 --android-build 52 --verify-only
```

The latter uses existing Gradle Direct/Play outputs; use `--apk /path/... --aab /path/...` if needed. Legacy `release_android.sh -r` now only verifies the existing files. This intentionally replaces its unsafe old behavior of signing again, changing release notes, and committing and pushing the entire working tree.

## Actual distribution, after validation

- Open the `.xcarchive` in Xcode Organizer for export/distribution if not already explicitly uploaded. Verify processed build and existing localized notes/screenshots/privacy labels in App Store Connect, then submit manually.
- Drag `placelog-play.aab` into the correct Play Console track only after checking Data Safety, review restrictions and release notes. Do not publish directly to production without the intended track authorization.
- The website directory contains `website/download/placelog.apk` and `website/download/update_android.json`; only the version fields change and `releaseNotes`/`downloadUrl` are preserved exactly. To deploy, isolate the website changes from development work, compare against remote `main`, copy the APK and update JSON, update APK download links in `_site-source/homepage.html` to `?v=<versionCode>`, run `python3 scripts/generate-homepages.py` and `--check`, review the exact changed paths and publish only those. Verify Pages deployment and download hashes/signature. Do not add the AAB to the public website.

The certificate fingerprint pin matches the established production Android certificate and upload certificate used by both flavors. An intentionally approved future signing-key migration requires reviewing and updating this pin; a signature mismatch must never be ignored.
