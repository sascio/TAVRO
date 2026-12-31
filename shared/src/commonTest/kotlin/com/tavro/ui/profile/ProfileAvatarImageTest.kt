// Expert GG round49 (sascio). Compile UNVERIFIED; CI gate.
// Pins ProfileAvatarImage pure derivations against shipped :app
// semantics: blank placeholder, locked-external -> default preset,
// unlocked-external -> opaque slot, custom/uri/path passthrough,
// preset normalization, render branch order. Opaque ids only.
package com.tavro.ui.profile

import kotlin.test.Test
import kotlin.test.assertEquals

class ProfileAvatarImageTest {

    @Test
    fun blankIsPlaceholderNeverDefaultPreset() {
        assertEquals(
            AvatarImageRequest(AvatarImageKind.BLANK, ""),
            avatarImageRequest(""),
        )
        assertEquals(
            AvatarImageKind.BLANK,
            avatarImageRequest("   ", externalUnlocked = true).kind,
        )
    }

    @Test
    fun lockedExternalFallsBackToDefaultPreset() {
        assertEquals(
            AvatarImageRequest(AvatarImageKind.PRESET, "default1"),
            avatarImageRequest("gift:opaque-1", externalUnlocked = false),
        )
    }

    @Test
    fun unlockedExternalStaysOpaque() {
        assertEquals(
            AvatarImageRequest(AvatarImageKind.OPAQUE_EXTERNAL, "gift:opaque-1"),
            avatarImageRequest("gift:opaque-1", externalUnlocked = true),
        )
    }

    @Test
    fun customUriAndAbsolutePathPassThroughOpaque() {
        assertEquals(
            AvatarImageRequest(AvatarImageKind.CUSTOM, "custom:avatar_custom_1.png"),
            avatarImageRequest("custom:avatar_custom_1.png"),
        )
        assertEquals(
            AvatarImageKind.URI,
            avatarImageRequest("file:///data/avatar.png").kind,
        )
        assertEquals(
            AvatarImageKind.URI,
            avatarImageRequest("content://media/avatar").kind,
        )
        assertEquals(
            AvatarImageKind.ABSOLUTE_PATH,
            avatarImageRequest("/data/avatar.png").kind,
        )
    }

    @Test
    fun presetNormalizesAndUnknownDefaults() {
        assertEquals(
            AvatarImageRequest(AvatarImageKind.PRESET, "default3"),
            avatarImageRequest("default3.webp"),
        )
        assertEquals(
            AvatarImageRequest(AvatarImageKind.PRESET, "default1"),
            avatarImageRequest("not-a-preset"),
        )
    }

    @Test
    fun renderDecisionBranchOrder() {
        val blank = avatarImageRequest("")
        val external = avatarImageRequest("gift:x", externalUnlocked = true)
        val preset = avatarImageRequest("default2")
        // Blank wins even if seams offer content.
        assertEquals(
            AvatarRenderDecision.PLACEHOLDER,
            avatarRenderDecision(blank, hasExternalContent = true, hasModel = true),
        )
        // Unlocked external prefers slot, falls to model, else placeholder.
        assertEquals(
            AvatarRenderDecision.EXTERNAL,
            avatarRenderDecision(external, hasExternalContent = true, hasModel = true),
        )
        assertEquals(
            AvatarRenderDecision.MODEL,
            avatarRenderDecision(external, hasExternalContent = false, hasModel = true),
        )
        assertEquals(
            AvatarRenderDecision.PLACEHOLDER,
            avatarRenderDecision(external, hasExternalContent = false, hasModel = false),
        )
        // Preset: model or placeholder.
        assertEquals(
            AvatarRenderDecision.MODEL,
            avatarRenderDecision(preset, hasExternalContent = true, hasModel = true),
        )
        assertEquals(
            AvatarRenderDecision.PLACEHOLDER,
            avatarRenderDecision(preset, hasExternalContent = false, hasModel = false),
        )
    }
}
