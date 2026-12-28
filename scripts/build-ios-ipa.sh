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
