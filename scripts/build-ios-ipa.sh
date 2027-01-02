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
# COMPONENT-LICENCES + the Inter/Oswald OFL texts ship in the same folder
# (fonts are synced into the app), so they are gated here too; Apache-2.0
# and JetBrains Sans texts are still owed and stay a --strict-licences
# distribution blocker in scripts/verify-ipa-gate.py, not a build break.
for licence_file in OpenSourceLicences.txt COMPONENT-LICENCES.txt LGPL-3.0.txt GPL-3.0.txt Inter-OFL.txt Oswald-OFL.txt; do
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

# --- MPVKit static-link verification. MPVKit 1.1.1 (LGPL product) ships
# every target as a static archive wrapped in a .framework bundle (verified
# against the pinned zips: no LC_ID_DYLIB/LC_LOAD_DYLIB anywhere, MoltenVK
# included), so all of it is absorbed into the app executable at link time
# via OTHER_LDFLAGS and nothing may be embedded in Frameworks/. Embedding
# the archives shipped ~65 MiB dyld can never load, and otool -L on an
# archive prints member-header lines starting with the absolute binary
# path, which the old gate misread as build-machine dependencies
# (run 52703646228: "Libmpv references build-machine path: /Users/...").
# Expected list is derived from shared/mpvkit-lgpl.properties so this check
# cannot drift from fetchMpvKit / the pbxproj link flags.
mpvkit_properties="${repository_root}/shared/mpvkit-lgpl.properties"
if [[ ! -f "${mpvkit_properties}" ]]; then
    echo "Missing ${mpvkit_properties}; player sources must land before IPA" >&2
    exit 1
fi
mpvkit_frameworks=()
while IFS= read -r framework_name; do
    case "${framework_name}" in
        *GPL*|*Libsmbclient*)
            echo "GPL MPVKit target forbidden: ${framework_name}" >&2; exit 1 ;;
    esac
    mpvkit_frameworks+=("${framework_name}")
done < <(sed -nE 's/^([A-Za-z][A-Za-z0-9_]*)=.*/\1/p' "${mpvkit_properties}")
if [[ "${#mpvkit_frameworks[@]}" -ne 28 ]]; then
    echo "Expected 28 MPVKit targets in properties, got ${#mpvkit_frameworks[@]}" >&2
    exit 1
fi

# Nothing embedded: TavroShared is static too, so Frameworks/ must contain
# no .framework bundles at all.
frameworks_dir="${app_path}/Frameworks"
if [[ -d "${frameworks_dir}" ]]; then
    for framework_path in "${frameworks_dir}"/*.framework; do
        [[ -d "${framework_path}" ]] || continue
        echo "Unexpected embedded framework (MPVKit is static, link-time only): ${framework_path}" >&2
        exit 1
    done
fi

# Load commands: the app executable may reference system paths only; no
# @rpath MPVKit dependency (static archives record none) and no
# build-machine path (shared/build/..., /Users/...) may remain. Only
# tab-indented otool -L lines are dependencies; header lines are not.
check_load_commands() {
    local binary_path="$1" label="$2" dependency
    while IFS= read -r dependency; do
        case "${dependency}" in
            *shared/build/*|/Users/*|/home/*)
                echo "${label} references build-machine path: ${dependency}" >&2
                return 1 ;;
            /System/Library/*|/usr/lib/*) ;;
            @rpath/*.debug.dylib)
                # Xcode Debug builds split the app into a stub executable
                # plus <name>.debug.dylib inside the bundle; the stub's
                # @rpath reference to it is expected in Debug only. The
                # dylib itself is checked below like the executable.
                if [[ "${configuration}" != "Debug" ]]; then
                    echo "${label} references unexpected dependency: ${dependency}" >&2
                    return 1
                fi
                ;;
            *)
                echo "${label} references unexpected dependency: ${dependency}" >&2
                return 1 ;;
        esac
    done < <(otool -L "${binary_path}" | awk '/^\t/{print $1}')
}
check_load_commands "${app_path}/${executable}" "App executable"
for debug_dylib in "${app_path}"/*.debug.dylib; do
    [[ -f "${debug_dylib}" ]] || continue
    if [[ "${configuration}" != "Debug" ]]; then
        echo "Unexpected debug dylib in ${configuration} build: ${debug_dylib}" >&2
        exit 1
    fi
    check_load_commands "${debug_dylib}" "Debug dylib"
done

# Rpaths: otool -L never prints LC_RPATH, so audit it directly. Only
# bundle-relative / system rpaths may remain, never a build-machine path
# (e.g. a Kotlin/Native -rpath into shared/build leaking via TavroShared).
while IFS= read -r rpath; do
    case "${rpath}" in
        *shared/build/*|/Users/*|/home/*)
            echo "App executable rpath references build-machine path: ${rpath}" >&2
            exit 1 ;;
        @executable_path|@executable_path/*|@loader_path|@loader_path/*|/System/Library/*|/usr/lib/*) ;;
        *)
            echo "App executable references unexpected rpath: ${rpath}" >&2
            exit 1 ;;
    esac
done < <(otool -l "${app_path}/${executable}" | awk '/LC_RPATH/{found=NR+2} NR==found{print $2}')
echo "MPVKit static link verified: 28 link-time targets, none embedded, system deps only"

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
