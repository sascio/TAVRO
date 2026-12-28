# TAVRO icon set generation

The multiplatform (iOS) conversion cannot rely on the AndroidX
material-icons-extended artifact (82 files, 116 distinct material-icon
import paths at the time of the spike). TAVRO therefore generates the icons
it actually uses into its own icon set,
`app/src/main/java/com/tavro/ui/icons/TavroIconSet.kt`, with identical path
data, viewport, fill and `autoMirror` flags, so the UI look does not change.

Call-site pattern (only the qualifier changes):

```kotlin
// before
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
Icon(Icons.Outlined.Check, contentDescription = null)

// after
import com.tavro.ui.icons.TavroIconSet
Icon(TavroIconSet.Outlined.Check, contentDescription = null)
```

Auto-mirrored icons keep their RTL behaviour:
`Icons.AutoMirrored.Outlined.ArrowBack` becomes
`TavroIconSet.AutoMirrored.Outlined.ArrowBack` (generated with
`autoMirror = true`; Arabic is an RTL language in TAVRO).

## Commands

```bash
python3 icon-tools/generate_tavro_icons.py           # regenerate TavroIconSet.kt
python3 icon-tools/generate_tavro_icons.py --check   # fail if generated file drifts
python3 icon-tools/generate_tavro_icons.py --scan    # remaining material-icon imports
python3 icon-tools/generate_tavro_icons.py --convert # rewrite fully-covered files
```

The generator downloads the pinned upstream sources jars (material-icons
1.7.5, the version Compose BOM 2024.11.00 already ships) from Google Maven
into `icon-tools/.cache/` (git-ignored) and parses the path commands out of
them. The generated file carries only the upstream open-source licence
header.

`--convert` only rewrites files whose every `Icons.*` use (and every
non-wildcard material-icon import) is already in `icons-manifest.txt`.
Wildcard imports (`outlined.*`, `filled.*`, ...) are handled by enumerating
the file's actual `Icons.*` uses: if every use is generated, the wildcard
import is dropped with the rest; a single not-yet-generated use leaves the
file untouched. In converted files the material-icon imports are removed
entirely. Files that still use icons outside the manifest stay untouched
until those icons are added.

## Growing the set

1. Run `--scan` to see the remaining import paths, most-used first.
2. Add the next batch to `icons-manifest.txt`
   (`outlined/Name`, `filled/Name`, `automirrored/outlined/Name`, ...).
3. Regenerate, run `--convert`, keep Android CI green.
4. When `--scan` shows no remaining imports, drop the
   material-icons-extended dependency from `app/build.gradle.kts` and the
   version catalog. `TavroIconSet.kt` only uses Compose UI graphics types,
   so it can move to commonMain unchanged.
