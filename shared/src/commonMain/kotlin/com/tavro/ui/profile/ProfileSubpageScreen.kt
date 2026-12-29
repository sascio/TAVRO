package com.tavro.ui.profile

import com.tavro.ui.components.PlatformBackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Profile management subpage screen that delegates directly to the redesigned [ProfileManagementSheet]
 * ("Who's watching?" screen) in compliance with the monochrome frosted glass design language.
 */
@Composable
fun ProfileSubpageScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    PlatformBackHandler(onBack = onBackClick)
    ProfileManagementSheet(
        onDismiss = onBackClick,
        modifier = modifier
    )
}
