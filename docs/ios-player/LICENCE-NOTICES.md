# Licence Notices — DRAFT for sascio approval

TAVRO's rule: no credit to anyone anywhere except open-source licences.
These notices are that allowed exception. Presentation (in-app About /
licences screen) needs sascio's approval before shipping.

## Notice text (draft)
> This app uses libmpv and FFmpeg, provided via MPVKit (LGPL product),
> licensed under the GNU Lesser General Public License v3.0.
> MPVKit: https://github.com/mpvkit/MPVKit
> mpv: https://mpv.io — FFmpeg: https://ffmpeg.org
> The full LGPL v3.0 licence text is included with this app
> [TODO: bundle licence text file + link from About screen].
> Corresponding source for the LGPL components is available from the
> upstream projects above at the pinned version (MPVKit 1.1.1,
> mpv v0.42.0, FFmpeg n9.1).

TODO before ship: enumerate every bundled LGPL component in the 28
XCFrameworks (libass, FreeType, HarfBuzz, etc. as applicable) with its
own licence (MIT/BSD/LGPL/ISC) from upstream MPVKit manifests — do not
ship this draft as the complete notice.

## Relinkability note
LGPL v3.0 requires users be able to relink the app with a modified
version of the LGPL libraries. Current design keeps MPVKit as separate
dynamic XCFrameworks (not statically linked into TavroShared), which is
the relink-friendly shape. Open points for sascio:
- Unsigned IPA + sideload re-signing: replacing a framework inside the
  IPA and re-signing is the practical relink path; confirm this is
  acceptable and document it if required.
- If the shell later static-links TavroShared with MPVKit symbols
  absorbed, relinkability obligations get harder — avoid.
- GPL product of MPVKit must never be used (would impose GPL on TAVRO).
