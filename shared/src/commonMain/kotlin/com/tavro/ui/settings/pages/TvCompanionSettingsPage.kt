// Expert CL round22 (sascio): PR77 68c7dd0 TvCompanionSettingsPage (35L) caller-resolved seam.
// Scaffold/header/spacers verbatim; snackbar + panel binding caller-side via
// the panel slot (presence/state only, see TvCompanionPanelModels).
// Unwired, compile UNVERIFIED.
package com.tavro.ui.settings.pages

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.tavro.ui.settings.components.OpenSettingsSectionHeader
import com.tavro.ui.settings.components.SettingsScaffold
import com.tavro.ui.theme.Dimens

@Composable
fun TvCompanionSettingsPage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    panel: @Composable () -> Unit
) {
    SettingsScaffold(
        title = "TAVRO TV",
        onBack = onBack,
        modifier = modifier
    ) { _ ->
        OpenSettingsSectionHeader(title = "TV Companion & Remote")

        Spacer(modifier = Modifier.height(Dimens.spacing12))

        panel()

        Spacer(modifier = Modifier.height(Dimens.spacing24))
    }
}
