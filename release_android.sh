#!/bin/bash
# Backward-compatible Android entry point. Publication is intentionally separate.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
if [[ "${1:-}" == '-r' ]]; then
  shift
  echo 'Legacy -r now verifies existing APK/AAB only; it does not overwrite release notes or publish.'
  exec "$ROOT/release.sh" android --verify-only "$@"
fi
exec "$ROOT/release.sh" android "$@"
