#!/usr/bin/env bash
set -euo pipefail

project_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"

# Install build tools and Qt on Arch-based systems.
if command -v pacman >/dev/null 2>&1; then
    sudo pacman -S --needed base-devel cmake qt6-base qt6-declarative qt6-multimedia curl tar
else
    for tool in cmake c++ curl tar; do
        if ! command -v "$tool" >/dev/null 2>&1; then
            echo "Missing required tool: $tool" >&2
            echo "Install CMake, a C++20 compiler, Qt 6 (Quick, Quick Controls, Multimedia), curl, and tar, then run this script again." >&2
            exit 1
        fi
    done
fi

cmake -S "$project_dir" -B "$project_dir/build" -DCMAKE_BUILD_TYPE=Release
cmake --build "$project_dir/build" --parallel
cmake --install "$project_dir/build" --prefix "$HOME/.local"

echo
echo "Ame is installed. Start it with: ame"
