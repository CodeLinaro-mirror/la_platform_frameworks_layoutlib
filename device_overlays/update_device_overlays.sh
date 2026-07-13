#!/bin/bash
#
# Copyright (C) 2026 The Android Open Source Project
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#      http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
#

set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ANDROID_BUILD_TOP="$(cd "${SCRIPT_DIR}/../../.." && pwd)"

README_FILE="${SCRIPT_DIR}/README.txt"

if [[ ! -f "$README_FILE" ]]; then
    echo "Error: README.txt not found at $README_FILE" >&2
    exit 1
fi

echo "Updating layoutlib device overlays from device/google/..."

while IFS= read -r line || [[ -n "$line" ]]; do
    # Match lines starting with '- ' containing a source path and a target directory (e.g., - path -> target)
    if [[ "$line" =~ ^-[[:space:]]+([^[:space:]]+)[[:space:]]*-\>[[:space:]]*([^[:space:]]+) ]]; then
        source_path="${BASH_REMATCH[1]}"
        target="${BASH_REMATCH[2]}"

        echo "Updating '${target}' using '${source_path}'..."

        SOURCE_DIR="${ANDROID_BUILD_TOP}/device/google/${source_path}"
        TARGET_DIR="${SCRIPT_DIR}/${target}"

        if [[ ! -d "${SOURCE_DIR}/res" ]]; then
            echo "Warning: Source directory '${SOURCE_DIR}/res' does not exist. Skipping." >&2
            continue
        fi

        # Safely remove existing res directory in the destination and recreate
        rm -rf "${TARGET_DIR}/res"
        mkdir -p "${TARGET_DIR}/res"

        # Only copy the directory exactly named 'values' inside the source 'res' directory
        if [[ -d "${SOURCE_DIR}/res/values" ]]; then
            cp -R "${SOURCE_DIR}/res/values" "${TARGET_DIR}/res/values"
        fi
    fi
done < "$README_FILE"

echo "Update complete!"
