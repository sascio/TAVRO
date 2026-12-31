// Expert DK round28 (sascio, 2026-12-31). Compile UNVERIFIED. UNWIRED:
// nothing calls this yet. CommonMain licences sheet so the notices are
// reachable inside CMP without the Swift placeholder (DG gate step 2).
// The CMP About dialog list is Android-shaped and lacks the MPVKit LGPL
// notice; this catalogue carries it explicitly. Full texts are NOT
// copied into Kotlin: the caller resolves each bundled file's text
// (iOS Licences/ bundle folder today; compose resources later), so the
// sheet can never drift from the six shipped Licences/ texts the IPA
// gate checks. Entry install / DI / secret binding: none here.
package com.tavro.ui.licences

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.TextPrimary
import com.tavro.ui.theme.TextSecondary

/**
 * One licence notice. [bundledFileName] is the shipped text the caller
 * loads verbatim (null only for a summary-only entry). [verified] is
 * false while the per-component enumeration is incomplete
 * (COMPONENT-LICENCES.txt rows are UNVERIFIED; distribution NO-GO) —
 * the sheet must never present an unverified entry as ship-complete.
 */
data class LicenceDocument(
    val id: String,
    val title: String,
    val summary: String,
    val bundledFileName: String?,
    val verified: Boolean,
)

/** The six texts scripts/build-ios-ipa.sh requires in the built app. */
val REQUIRED_BUNDLED_LICENCE_FILES: List<String> = listOf(
    "OpenSourceLicences.txt",
    "LGPL-3.0.txt",
    "GPL-3.0.txt",
    "COMPONENT-LICENCES.txt",
    "Inter-OFL.txt",
    "Oswald-OFL.txt",
)

/**
 * Default catalogue: MPVKit LGPL notice first (the entry the About
 * dialog drops), then every required bundled text. Summaries mirror
 * OpenSourceLicences.txt / LICENCE-NOTICES.md at head d390a7a; they do
 * not replace the full texts and claim no verification that the
 * licence-evidence collector has not done.
 */
fun defaultLicenceDocuments(): List<LicenceDocument> = listOf(
    LicenceDocument(
        id = "mpvkit-lgpl",
        title = "MPVKit / libmpv / FFmpeg — LGPL v3.0",
        summary = "This app uses libmpv and FFmpeg, provided via MPVKit " +
            "(LGPL product), licensed under the GNU Lesser General " +
            "Public License v3.0. All 28 MPVKit targets are " +
            "static-linked; no MPVKit framework is embedded. Full " +
            "notice: OpenSourceLicences.txt; terms: LGPL-3.0.txt and " +
            "the GPL-3.0.txt terms it incorporates.",
        bundledFileName = "OpenSourceLicences.txt",
        verified = false,
    ),
    LicenceDocument(
        id = "open-source-licences",
        title = "Open-source licences (full notice)",
        summary = "Bundled components, pinned versions and the " +
            "not-ship-complete caveats, verbatim from the shipped file.",
        bundledFileName = "OpenSourceLicences.txt",
        verified = false,
    ),
    LicenceDocument(
        id = "lgpl-3",
        title = "GNU LGPL v3.0 (full text)",
        summary = "Full licence text for the MPVKit LGPL components.",
        bundledFileName = "LGPL-3.0.txt",
        verified = true,
    ),
    LicenceDocument(
        id = "gpl-3",
        title = "GNU GPL v3.0 (full text)",
        summary = "The GPL terms the LGPL incorporates by reference.",
        bundledFileName = "GPL-3.0.txt",
        verified = true,
    ),
    LicenceDocument(
        id = "component-licences",
        title = "Per-component licences",
        summary = "Enumeration skeleton: rows stay UNVERIFIED until " +
            "filled from each upstream licence file at the pinned " +
            "version. Apache-2.0 full text and JetBrains Sans licence " +
            "are still owed; distribution stays NO-GO until then.",
        bundledFileName = "COMPONENT-LICENCES.txt",
        verified = false,
    ),
    LicenceDocument(
        id = "inter-ofl",
        title = "Inter — SIL OFL 1.1",
        summary = "Bundled font licence, full text in the shipped file.",
        bundledFileName = "Inter-OFL.txt",
        verified = true,
    ),
    LicenceDocument(
        id = "oswald-ofl",
        title = "Oswald — SIL OFL 1.1",
        summary = "Bundled font licence, full text in the shipped file.",
        bundledFileName = "Oswald-OFL.txt",
        verified = true,
    ),
)

/** True only when every required bundled text has a catalogue entry. */
fun licenceCatalogueCoversRequiredFiles(
    documents: List<LicenceDocument>,
): Boolean {
    val covered = documents.mapNotNull { it.bundledFileName }.toSet()
    return REQUIRED_BUNDLED_LICENCE_FILES.all { it in covered }
}

/**
 * Licences sheet (commonMain). [loadLicenceText] is caller-resolved:
 * return the bundled file's verbatim text, or null when this build
 * cannot read it — the sheet then shows the summary plus an honest
 * unavailable line instead of fabricating licence text.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicenceSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    documents: List<LicenceDocument> = defaultLicenceDocuments(),
    loadLicenceText: (LicenceDocument) -> String? = { null },
) {
    var expandedId by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
        ) {
            Text(
                text = "Open-source licences",
                style = AppTypography.titleLarge.copy(
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                ),
            )
            documents.forEach { document ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            expandedId =
                                if (expandedId == document.id) null else document.id
                        }
                        .padding(vertical = 12.dp),
                ) {
                    Text(
                        text = document.title,
                        style = AppTypography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary,
                        ),
                    )
                    Text(
                        text = document.summary,
                        style = AppTypography.bodySmall.copy(color = TextSecondary),
                    )
                    if (expandedId == document.id) {
                        val fullText = remember(document.id) {
                            loadLicenceText(document)
                        }
                        Text(
                            text = fullText
                                ?: "Full text unavailable in this build.",
                            style = AppTypography.bodySmall.copy(
                                color = TextSecondary,
                            ),
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
                HorizontalDivider()
            }
        }
    }
}
