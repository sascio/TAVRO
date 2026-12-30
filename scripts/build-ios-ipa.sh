#!/usr/bin/env bash
#
# TAVRO iOS unsigned IPA packaging.
#
# Builds the iosApp Xcode project for a physical device with code signing
# fully disabled, verifies the resulting .app, and packages it as an
# unsigned .ipa (Payload/TAVRO.app zipped). Unsigned is the distribution
# shape: AltStore/SideStore re-sign the IPA with the user's own Apple ID at
# install time, so CI needs no Apple credentials and none are read here.
#
# There is deliberately no signed mode yet. When a paid developer account
# exists, archive/export signing gets added as its own change instead of
# growing this script speculatively.
#
# Usage:
#   scripts/build-ios-ipa.sh [version]
#
#   version   Expected marketing version. Defaults to MARKETING_VERSION in
#             iosApp/Configuration/Version.xcconfig. The build fails if the
#             built Info.plist does not match, so a stale xcconfig cannot
#             silently ship under the wrong version.
#
# Environment:
#   IOS_CONFIGURATION       Debug | Release (default Release)
#   IOS_DERIVED_DATA_PATH   DerivedData directory
#                           (default build/ios-derived-<configuration>)
#   IOS_IPA_OUTPUT_DIR      Output directory (default build/ios-ipa)
#
# Requires macOS with Xcode and a JDK 17 on JAVA_HOME/PATH (the Xcode Run
# Script phase invokes Gradle to build and embed the Kotlin framework).

set -euo pipefail

repository_root="$(cd "$(dirname "$0")/.." && pwd -P)"
version_file="${repository_root}/iosApp/Configuration/Version.xcconfig"

version="${1:-}"
if [[ -z "${version}" ]]; then
    version="$(sed -nE 's/^[[:space:]]*MARKETING_VERSION[[:space:]]*=[[:space:]]*([^[:space:]#]+).*$/\1/p' \
        "${version_file}" | head -n 1)"
fi
if [[ ! "${version}" =~ ^[0-9A-Za-z][0-9A-Za-z._-]*$ ]]; then
    echo "Invalid IPA version: '${version}'" >&2
    exit 1
fi

configuration="${IOS_CONFIGURATION:-Release}"
case "${configuration}" in
    Debug) configuration_slug="debug" ;;
    Release) configuration_slug="release" ;;
    *)
        echo "Unsupported iOS configuration: ${configuration}" >&2
        exit 1
        ;;
esac

derived_data="${IOS_DERIVED_DATA_PATH:-${repository_root}/build/ios-derived-${configuration_slug}}"
output_directory="${IOS_IPA_OUTPUT_DIR:-${repository_root}/build/ios-ipa}"
mkdir -p "${output_directory}"

# App icon. The asset catalog references app-icon-1024.png, but no 1024px
# master artwork is committed yet (the highest-resolution source in the
# repo is the 512px Android Play Store icon, and binary files cannot be
# pushed through the current GitHub connector route). So when the file is
# absent, derive the 1024px icon from the real Android artwork instead of
# shipping a placeholder: scripts/generate-ios-app-icon.py reconstructs
# the flat mark crisply (needs Pillow), with a plain macOS `sips` upscale
# as fallback so CI never blocks on Pillow. A committed
# app-icon-1024.png (real master artwork) always wins and disables this.
icon_path="${repository_root}/iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/app-icon-1024.png"
android_icon="${repository_root}/app/src/main/ic_launcher-playstore.png"
if [[ ! -f "${icon_path}" ]]; then
    if [[ ! -f "${android_icon}" ]]; then
        echo "No iOS app icon and no Android source icon at ${android_icon}" >&2
        exit 1
    fi
    echo "Generating 1024px app icon from Android artwork: ${icon_path}"
    if ! python3 "${repository_root}/scripts/generate-ios-app-icon.py" \
            "${android_icon}" "${icon_path}"; then
        echo "Pillow generator unavailable; falling back to sips upscale" >&2
        sips -z 1024 1024 "${android_icon}" --out "${icon_path}" >/dev/null
    fi
fi
# Fail loudly on a wrong-size icon instead of letting actool silently
# ship a blurry or rejected asset.
icon_width="$(sips -g pixelWidth "${icon_path}" | awk '/pixelWidth/ {print $2}')"
icon_height="$(sips -g pixelHeight "${icon_path}" | awk '/pixelHeight/ {print $2}')"
if [[ "${icon_width}" != "1024" || "${icon_height}" != "1024" ]]; then
    echo "App icon must be 1024x1024, got ${icon_width}x${icon_height}" >&2
    exit 1
fi


# MPVKit (LGPL) pre-fetch: fail fast on network/checksum before the Xcode
# build. Idempotent; the ios-ipa workflow also pre-fetches (with cache), so
# this is normally a no-op verify. Never add GPL targets to the properties.
echo "Fetching/verifying MPVKit LGPL frameworks"
(cd "${repository_root}" && ./gradlew :shared:fetchMpvKit --console=plain)

echo "Building TAVRO ${version} (${configuration}, unsigned)"
xcodebuild -version

build_started=${SECONDS}
xcodebuild \
    -project "${repository_root}/iosApp/iosApp.xcodeproj" \
    -scheme iosApp \
    -configuration "${configuration}" \
    -sdk iphoneos \
    -destination 'generic/platform=iOS' \
    -derivedDataPath "${derived_data}" \
    -showBuildTimingSummary \
    CODE_SIGNING_ALLOWED=NO \
    CODE_SIGNING_REQUIRED=NO \
    CODE_SIGN_IDENTITY= \
    CODE_SIGN_ENTITLEMENTS= \
    build
build_elapsed=$((SECONDS - build_started))
echo "::notice title=Xcode build timing::${build_elapsed}s"

app_path="${derived_data}/Build/Products/${configuration}-iphoneos/TAVRO.app"
if [[ ! -d "${app_path}" ]]; then
    echo "iOS build did not produce ${app_path}" >&2
    exit 1
fi

# Verify what was actually built, not what was asked for.
built_version="$(/usr/libexec/PlistBuddy -c 'Print :CFBundleShortVersionString' "${app_path}/Info.plist")"
built_bundle_id="$(/usr/libexec/PlistBuddy -c 'Print :CFBundleIdentifier' "${app_path}/Info.plist")"
executable="$(/usr/libexec/PlistBuddy -c 'Print :CFBundleExecutable' "${app_path}/Info.plist")"

if [[ "${built_version}" != "${version}" ]]; then
    echo "Built version ${built_version} does not match expected ${version}" >&2
    exit 1
fi
case "${built_bundle_id}" in
    com.tavro.app|com.tavro.app.*) ;;
    *)
        echo "Unexpected bundle identifier: ${built_bundle_id}" >&2
        exit 1
        ;;
esac
if [[ ! -f "${app_path}/${executable}" ]]; then
    echo "App executable missing: ${app_path}/${executable}" >&2
    exit 1
fi

# Shell declarations that must survive into the built bundle: the draft
# privacy manifest (prepared ahead of any App Store submission) and the
# background-audio mode (main-player playback only; hero pauses in the
# background and PiP is parked for the MVP, so no other mode may sneak in).
if [[ ! -f "${app_path}/PrivacyInfo.xcprivacy" ]]; then
    echo "PrivacyInfo.xcprivacy missing from built app" >&2
    exit 1
fi

# LGPL bundle gate: MPVKit (LGPL v3.0) notices + licence texts must ship
# inside the app bundle; an IPA without them must not be produced.
for licence_file in OpenSourceLicences.txt LGPL-3.0.txt GPL-3.0.txt; do
    if [[ ! -s "${app_path}/Licences/${licence_file}" ]]; then
        echo "Licence bundle missing from built app: Licences/${licence_file}" >&2
        exit 1
    fi
done
background_modes="$(/usr/libexec/PlistBuddy -c 'Print :UIBackgroundModes' "${app_path}/Info.plist" 2>/dev/null || true)"
if [[ "${background_modes}" != *"audio"* ]]; then
    echo "UIBackgroundModes must declare audio for main playback, got: ${background_modes}" >&2
    exit 1
fi

# A nested framework sharing the app bundle id is rejected at install time
# (ITMS-90685 class of failure); catch it here instead of on a device.
if [[ -d "${app_path}/Frameworks" ]]; then
    for nested_plist in "${app_path}"/Frameworks/*.framework/Info.plist; do
        [[ -f "${nested_plist}" ]] || continue
        nested_id="$(/usr/libexec/PlistBuddy -c 'Print :CFBundleIdentifier' "${nested_plist}" 2>/dev/null || true)"
        if [[ -n "${nested_id}" && "${nested_id}" == "${built_bundle_id}" ]]; then
            echo "Nested framework bundle id clashes with app: ${nested_id}" >&2
            exit 1
        fi
    done
fi

# --- MPVKit embed verification (Option A: static TavroShared, app embeds
# the 27 LGPL dynamic frameworks; MoltenVK is a static .a, not embedded).
# Expected list is derived from shared/mpvkit-lgpl.properties so this check
# cannot drift from fetchMpvKit / the pbxproj embed phase.
mpvkit_properties="${repository_root}/shared/mpvkit-lgpl.properties"
if [[ ! -f "${mpvkit_properties}" ]]; then
    echo "Missing ${mpvkit_properties}; player sources must land before IPA" >&2
    exit 1
fi
expected_frameworks=()
while IFS= read -r framework_name; do
    [[ "${framework_name}" == "MoltenVK" ]] && continue
    case "${framework_name}" in
        *GPL*|*Libsmbclient*)
            echo "GPL MPVKit target forbidden: ${framework_name}" >&2; exit 1 ;;
    esac
    expected_frameworks+=("${framework_name}")
done < <(sed -nE 's/^([A-Za-z][A-Za-z0-9_]*)=.*/\1/p' "${mpvkit_properties}")
if [[ "${#expected_frameworks[@]}" -ne 27 ]]; then
    echo "Expected 27 MPVKit frameworks in properties, got ${#expected_frameworks[@]}" >&2
    exit 1
fi

frameworks_dir="${app_path}/Frameworks"
if [[ ! -d "${frameworks_dir}" ]]; then
    echo "MPVKit frameworks missing: ${frameworks_dir} does not exist" >&2
    exit 1
fi
# Exactly the expected set: no missing, no extra (TavroShared is static, so
# nothing else may appear here; revisit if it ever becomes dynamic).
actual_frameworks=()
for framework_path in "${frameworks_dir}"/*.framework; do
    [[ -d "${framework_path}" ]] || continue
    actual_frameworks+=("$(basename "${framework_path}" .framework)")
done
if [[ "${#actual_frameworks[@]}" -ne 27 ]]; then
    echo "Expected exactly 27 embedded frameworks, got ${#actual_frameworks[@]}: ${actual_frameworks[*]}" >&2
    exit 1
fi
for framework_name in "${expected_frameworks[@]}"; do
    if [[ ! -d "${frameworks_dir}/${framework_name}.framework" ]]; then
        echo "Embedded MPVKit framework missing: ${framework_name}.framework" >&2
        exit 1
    fi
done
for framework_name in "${actual_frameworks[@]}"; do
    case " ${expected_frameworks[*]} " in
        *" ${framework_name} "*) ;;
        *) echo "Unexpected embedded framework: ${framework_name}.framework" >&2; exit 1 ;;
    esac
done

# Per-framework: real binary, arm64-only (no simulator/x86_64 slice), no
# symlinks into xcframework slices, bundle id present and != app id, and
# unsigned so AltStore/SideStore re-signing is clean.
for framework_name in "${expected_frameworks[@]}"; do
    framework_path="${frameworks_dir}/${framework_name}.framework"
    framework_binary="${framework_path}/${framework_name}"
    if [[ ! -f "${framework_binary}" ]]; then
        echo "Framework binary missing: ${framework_binary}" >&2
        exit 1
    fi
    if [[ -n "$(find "${framework_path}" -type l -print -quit)" ]]; then
        echo "Symlink shipped inside ${framework_name}.framework (must be dereferenced)" >&2
        exit 1
    fi
    lipo_info="$(lipo -info "${framework_binary}")"
    if [[ "${lipo_info}" != *"arm64"* || "${lipo_info}" == *"x86_64"* ]]; then
        echo "${framework_name} must be arm64-only, got: ${lipo_info}" >&2
        exit 1
    fi
    framework_id="$(/usr/libexec/PlistBuddy -c 'Print :CFBundleIdentifier' \
        "${framework_path}/Info.plist" 2>/dev/null || true)"
    if [[ -z "${framework_id}" || "${framework_id}" == "${built_bundle_id}" ]]; then
        echo "${framework_name} bundle id invalid/clashing: '${framework_id}'" >&2
        exit 1
    fi
    if codesign -dv "${framework_path}" >/dev/null 2>&1; then
        echo "${framework_name}.framework unexpectedly signed; must ship unsigned" >&2
        exit 1
    fi
done

# Load commands: every @rpath framework reference (app executable and each
# embedded framework, transitively) must resolve inside the bundle, and no
# build-machine path (shared/build/..., /Users/...) may remain. System
# paths (/System/Library, /usr/lib) are the only allowed absolutes.
check_load_commands() {
    local binary_path="$1" label="$2" dependency dependency_name
    while IFS= read -r dependency; do
        case "${dependency}" in
            *shared/build/*|/Users/*|/home/*)
                echo "${label} references build-machine path: ${dependency}" >&2
                return 1 ;;
            @rpath/*.framework/*)
                dependency_name="${dependency#@rpath/}"
                dependency_name="${dependency_name%%.framework/*}"
                if [[ ! -f "${frameworks_dir}/${dependency_name}.framework/${dependency_name}" ]]; then
                    echo "${label} @rpath dependency not in bundle: ${dependency}" >&2
                    return 1
                fi ;;
            /System/Library/*|/usr/lib/*|@executable_path/*|@loader_path/*) ;;
            /*)
                echo "${label} references unexpected absolute path: ${dependency}" >&2
                return 1 ;;
        esac
    done < <(otool -L "${binary_path}" | tail -n +2 | awk '{print $1}')
}
check_load_commands "${app_path}/${executable}" "App executable"
for framework_name in "${expected_frameworks[@]}"; do
    check_load_commands "${frameworks_dir}/${framework_name}.framework/${framework_name}" \
        "${framework_name}"
done
echo "MPVKit embed verified: 27 arm64 frameworks, unsigned, @rpath resolves in bundle"

# The whole point of this script is an unsigned artifact; if signing ever
# sneaks back in (project setting change, stray identity), fail loudly
# rather than publishing something sideload tools cannot re-sign cleanly.
if codesign -dv "${app_path}" >/dev/null 2>&1; then
    echo "App unexpectedly carries a code signature; refusing to package as unsigned" >&2
    exit 1
fi

package_started=${SECONDS}
package_root="$(mktemp -d "${TMPDIR:-/tmp}/tavro-ipa.XXXXXX")"
trap 'rm -rf "${package_root}"' EXIT

mkdir -p "${package_root}/Payload"
ditto "${app_path}" "${package_root}/Payload/TAVRO.app"

ipa_name="TAVRO-${version}-iOS-unsigned.ipa"
temporary_ipa="${package_root}/${ipa_name}"
(cd "${package_root}" && /usr/bin/zip -qry "${temporary_ipa}" Payload)
unzip -tq "${temporary_ipa}" >/dev/null

ipa_path="${output_directory}/${ipa_name}"
mv "${temporary_ipa}" "${ipa_path}"
package_elapsed=$((SECONDS - package_started))

ipa_size="$(stat -f%z "${ipa_path}")"
ipa_sha256="$(shasum -a 256 "${ipa_path}" | awk '{print $1}')"

echo "IPA: ${ipa_path}"
echo "Version: ${built_version}  Bundle: ${built_bundle_id}"
echo "Size: ${ipa_size} bytes"
echo "SHA-256: ${ipa_sha256}"
echo "::notice title=IPA packaging timing::${package_elapsed}s"

if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
    {
        echo "## Unsigned IPA"
        echo
        echo "- File: \`${ipa_name}\`"
        echo "- Version: ${built_version}"
        echo "- Bundle identifier: ${built_bundle_id}"
        echo "- Size: ${ipa_size} bytes"
        echo "- SHA-256: \`${ipa_sha256}\`"
        echo "- Xcode build: ${build_elapsed}s, packaging: ${package_elapsed}s"
    } >> "${GITHUB_STEP_SUMMARY}"
fi
