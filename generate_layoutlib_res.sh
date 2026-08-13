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

# This script generates layoutlib-res (res.zip) by combining base platform
# resources and overlays, then compiling and post-processing 9-patch assets.
#
# It is designed to be called from the Soong build system.

# Exit immediately if any command exits with a non-zero status
set -e

# Expected positional arguments from the Soong target:
# 1: Path to the SDK platforms data resources zip (sdk_platforms_data_res)
# 2: Path to the Framework resources dynamic colors zip (framework-res-dynamiccolors-zip)
# 3: Path to the aapt2 tool
# 4: Path to the soong_zip tool
# 5: The Soong generator directory (genDir)
# 6: The target output zip path (out)

if [ "$#" -ne 7 ]; then
    echo "Error: Expected exactly 7 arguments, but got $#."
    echo "Usage: $0 <sdk_platforms_data_res> <framework_res_dynamiccolors_zip> <aapt2_path> <soong_zip_path> <zipsync_path> <genDir> <out>"
    exit 1
fi

SDK_PLATFORMS_DATA_RES="$1"
FRAMEWORK_RES_DYNAMICCOLORS_ZIP="$2"
AAPT2="$3"
SOONG_ZIP="$4"
ZIPSYNC="$5"
GEN_DIR="$6"
OUT="$7"

# ==============================================================================
# 1. Resource Preparation
# ==============================================================================
prepare_base_resources() {
    echo "=== [1/4] Extracting and filtering base SDK and dynamic resources ==="
    # Extract base platform data resources to a subdirectory.
    "${ZIPSYNC}" -d "${GEN_DIR}/sdk_data" "${SDK_PLATFORMS_DATA_RES}"
    mkdir -p "${GEN_DIR}/data"
    cp -r "${GEN_DIR}/sdk_data/data"/* "${GEN_DIR}/data/"

    # Extract dynamic colors framework resources into a subdirectory.
    "${ZIPSYNC}" -d "${GEN_DIR}/dyn_data" "${FRAMEWORK_RES_DYNAMICCOLORS_ZIP}"
    mkdir -p "${GEN_DIR}/data/res"
    cp -r "${GEN_DIR}/dyn_data"/* "${GEN_DIR}/data/res/"

    # Delete configuration resources that are mobile country code (mcc)
    # or mobile network code (mnc) specific, as they are not needed by layoutlib.
    find "${GEN_DIR}/data/res" -path '*/values-mcc*' -o -path '*/values-mnc*' | xargs rm -rf
}

# ==============================================================================
# 2. Overlay Application
# ==============================================================================
apply_overlays() {
    echo "=== [2/4] Applying framework and device overlays ==="
    # Create the overlays output directory.
    mkdir -p "${GEN_DIR}/data/overlays"

    # Copy system overlays from frameworks/base packages.
    cp -r frameworks/base/packages/overlays/* "${GEN_DIR}/data/overlays"

    # Copy device overlays.
    cp -r frameworks/layoutlib/device_overlays/* "${GEN_DIR}/data/overlays"
}

# ==============================================================================
# 3. 9-Patch Asset Compilation (AAPT2 Pipeline)
# ==============================================================================
process_9patch_assets() {
    echo "=== [3/4] Processing and compiling 9-patch assets ==="
    local compiled_dir="${GEN_DIR}/compiled"
    local compiled_apk_dir="${GEN_DIR}/compiled_apk"

    # Create output directory for compiled intermediate assets.
    mkdir -p "${compiled_dir}"

    # Compile the 9-patch PNGs using aapt2 compile.
    "${AAPT2}" compile $(find "${GEN_DIR}/data/res" -name '*.9.png') -o "${compiled_dir}"

    # Create a minimal AndroidManifest.xml required for resource linking.
    echo '<?xml version="1.0" encoding="utf-8"?><manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.google.android.layoutlib" />' > "${GEN_DIR}/AndroidManifest.xml"

    # Link compiled resources to produce a processed compiled APK.
    "${AAPT2}" link -R "${compiled_dir}"/* -o "${GEN_DIR}/compiled.apk" --manifest "${GEN_DIR}/AndroidManifest.xml"

    # Extract the linked compiled APK to retrieve the processed 9-patch PNGs.
    mkdir -p "${compiled_apk_dir}"
    "${ZIPSYNC}" -d "${compiled_apk_dir}" "${GEN_DIR}/compiled.apk"

    # Post-process compiled asset directory/file names
    sanitize_compiled_assets "${compiled_apk_dir}"

    # Copy all newly compiled and processed resource assets back into the main data resources folder.
    cp -r "${compiled_apk_dir}/res"/* "${GEN_DIR}/data/res"
}

sanitize_compiled_assets() {
    local target_dir="$1"

    # Rename resource directories to strip out any '-v4' qualifier added by the build system.
    for f in $(find "${target_dir}/res" -maxdepth 1 -mindepth 1); do
        mv "$f" "${f/-v4/}" 2>/dev/null || true
    done

    # Rename the compiled 9-patch files from *.9.png to *.compiled.9.png.
    for f in $(find "${target_dir}/res" -name '*.9.png'); do
        mv "$f" "${f/.9.png/.compiled.9.png}"
    done
}

# ==============================================================================
# 4. Final Packaging
# ==============================================================================
package_final_archive() {
    echo "=== [4/4] Packaging layoutlib-res into final zip ==="
    # Compress the finalized data folder into the target zip using soong_zip.
    "${SOONG_ZIP}" -o "${OUT}" -C "${GEN_DIR}/data" -D "${GEN_DIR}/data"
}

# ==============================================================================
# Main Execution Flow
# ==============================================================================
main() {
    prepare_base_resources
    apply_overlays
    process_9patch_assets
    package_final_archive
    echo "=== layoutlib-res generation complete! ==="
}

main
