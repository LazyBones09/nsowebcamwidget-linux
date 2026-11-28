#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
target="${1:-$repo_root/media/other/mainloop_normal.ogg}"
temporary="$target.part"
url="https://raw.githubusercontent.com/incognitoman032/nsowebcamwidget/main/contents/media/other/mainloop_normal.ogg"

command -v curl >/dev/null || { echo "curl is required" >&2; exit 1; }
mkdir -p "$(dirname -- "$target")"
trap 'rm -f "$temporary"' EXIT
curl --fail --location --retry 3 "$url" --output "$temporary"
test -s "$temporary" || { echo "The downloaded music file is empty" >&2; exit 1; }
mv "$temporary" "$target"
trap - EXIT
echo "Downloaded the optional background track."
