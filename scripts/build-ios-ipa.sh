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
#   version   Marketing version to stamp into the build. Defaults to
#             MARKETING_VERSION in iosApp/Configuration/Version.xcconfig.
#             A release build passes the v* tag version here (the same tag
#             the Android versionName/versionCode derive from), and the
#             build fails if the built Info.plist does not match.
#
# Environment:
#   IOS_BUILD_NUMBER        CURRENT_PROJECT_VERSION override. Defaults to
#                           the Android versionCode derivation
#                           (major*1000000 + minor*1000 + patch) when the
#                           version is semantic; otherwise the xcconfig
#                           value stands. Must strictly increase per
#                           published IPA or sideload tools will not
#                           recognise an update.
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

# Build number: explicit override wins; otherwise derive it from a semantic
# version with the exact formula app/build.gradle.kts uses for the Android
# versionCode, so one v* tag yields one build number on both platforms.
# A non-semantic version (local experiment) leaves the xcconfig value alone.
build_number="${IOS_BUILD_NUMBER:-}"
if [[ -z "${build_number}" && "${version}" =~ ^([0-9]+)\.([0-9]+)\.([0-9]+)([-+].*)?$ ]]; then
    major="${BASH_REMATCH[1]}"
    minor="${BASH_REMATCH[2]}"
    patch="${BASH_REMATCH[3]}"
    if (( minor >= 1000 || patch >= 1000 )); then
        echo "Version '${version}': minor and patch must stay below 1000 for build-number derivation." >&2
        exit 1
    fi
    build_number=$(( major * 1000000 + minor * 1000 + patch ))
fi
if [[ -n "${build_number}" && ! "${build_number}" =~ ^[0-9]+$ ]]; then
    echo "Invalid IOS_BUILD_NUMBER: '${build_number}'" >&2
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

# Placeholder app icon. The repo carries no binary icon yet (real artwork
# lands with the first public IPA), and the asset catalog references
# app-icon-1024.png, so generate an opaque 1024px placeholder when the
# file is absent. Dropping a real icon at that path disables this.
icon_path="${repository_root}/iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/app-icon-1024.png"
if [[ ! -f "${icon_path}" ]]; then
    echo "Generating placeholder app icon: ${icon_path}"
    swift - "${icon_path}" <<'SWIFT'
import AppKit
import Foundation

let outputPath = CommandLine.arguments[1]
let size = NSSize(width: 1024, height: 1024)
let image = NSImage(size: size)
image.lockFocus()
NSColor(red: 0.04, green: 0.04, blue: 0.07, alpha: 1).setFill()
NSRect(origin: .zero, size: size).fill()
let letter = "T" as NSString
let attributes: [NSAttributedString.Key: Any] = [
    .font: NSFont.boldSystemFont(ofSize: 620),
    .foregroundColor: NSColor.white,
]
let letterSize = letter.size(withAttributes: attributes)
letter.draw(
    at: NSPoint(x: (1024 - letterSize.width) / 2, y: (1024 - letterSize.height) / 2 + 40),
    withAttributes: attributes
)
NSColor(red: 0.95, green: 0.45, blue: 0.85, alpha: 1).setFill()
NSRect(x: 332, y: 180, width: 360, height: 32).fill()
image.unlockFocus()
guard let tiff = image.tiffRepresentation,
      let bitmap = NSBitmapImageRep(data: tiff),
      let png = bitmap.representation(using: .png, properties: [:]) else {
    FileHandle.standardError.write("placeholder icon generation failed\n".data(using: .utf8)!)
    exit(1)
}
try png.write(to: URL(fileURLWithPath: outputPath))
SWIFT
fi

echo "Building TAVRO ${version} build ${build_number:-xcconfig} (${configuration}, unsigned)"
xcodebuild -version

# Stamp the release version into the build instead of relying on someone
# remembering to bump Version.xcconfig before tagging. The xcconfig stays
# the fallback for untagged local builds.
version_overrides=(
    "MARKETING_VERSION=${version}"
)
if [[ -n "${build_number}" ]]; then
    version_overrides+=("CURRENT_PROJECT_VERSION=${build_number}")
fi

build_started=${SECONDS}
xcodebuild \
    -project "${repository_root}/iosApp/iosApp.xcodeproj" \
    -scheme iosApp \
    -configuration "${configuration}" \
    -sdk iphoneos \
    -destination 'generic/platform=iOS' \
    -derivedDataPath "${derived_data}" \
    -showBuildTimingSummary \
    "${version_overrides[@]}" \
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
if [[ -n "${build_number}" ]]; then
    built_build_number="$(/usr/libexec/PlistBuddy -c 'Print :CFBundleVersion' "${app_path}/Info.plist")"
    if [[ "${built_build_number}" != "${build_number}" ]]; then
        echo "Built build number ${built_build_number} does not match expected ${build_number}" >&2
        exit 1
    fi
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
