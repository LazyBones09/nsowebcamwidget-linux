#!/usr/bin/env bash
set -euo pipefail

data_home="${XDG_DATA_HOME:-$HOME/.local/share}"
media_dir="${1:-$data_home/ame-webcam-widget/media}"

if [[ -d "$media_dir/ame_sprites" ]]; then
    exit 0
fi

command -v curl >/dev/null || { echo "curl is required to download Ame's media." >&2; exit 1; }
command -v tar >/dev/null || { echo "tar is required to unpack Ame's media." >&2; exit 1; }

temporary_dir="$(mktemp -d)"
trap 'rm -rf "$temporary_dir"' EXIT
archive="$temporary_dir/nsowebcamwidget.tar.gz"

curl --fail --silent --show-error --location --retry 2 \
    "https://github.com/incognitoman032/nsowebcamwidget/archive/refs/heads/main.tar.gz" \
    --output "$archive"
tar -xzf "$archive" -C "$temporary_dir"

source_media="$(find "$temporary_dir" -type d -path '*/contents/media' -print -quit)"
if [[ -z "$source_media" || ! -d "$source_media/ame_sprites" ]]; then
    echo "Couldn't find the media folder in the original project archive." >&2
    exit 1
fi

mkdir -p "$media_dir"
cp -a "$source_media/." "$media_dir/"
echo "Downloaded Ame's media to $media_dir"
