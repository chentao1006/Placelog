#!/bin/bash
set -euo pipefail
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
config="$(cd "$here/../.." && pwd)/Placelog/Config.plist"
scratch="$(mktemp -d "${TMPDIR:-/tmp}/placelog-life-event.XXXXXXXX")"
trap 'rm -rf -- "$scratch"' EXIT
swiftc -module-cache-path "$scratch/modules" "$here/LifeEventEngine.swift" "$here/main.swift" -o "$scratch/life-events"
"$scratch/life-events" "$config" "$@"
