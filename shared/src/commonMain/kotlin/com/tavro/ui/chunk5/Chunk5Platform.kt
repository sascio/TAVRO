// TAVRO UI conversion chunk 5 — expect/actual surface (library + profile).
// Android actuals wrap original APIs; iOS actuals noted. UI/UX unchanged.
package com.tavro.ui.chunk5

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

/** One-decimal US-locale formatting (Android: String.format(Locale.US,"%.1f"), iOS: NSNumberFormatter). */
expect fun platformFormatOneDecimal(value: Float): String
expect fun platformFormatOneDecimal(value: Double): String

/** Screen height in dp (Android: LocalConfiguration.screenHeightDp, iOS: UIScreen bounds / scale). */
@Composable
expect fun rememberPlatformScreenHeightDp(): Int

/** Avatar image picker (Android: ActivityResultContracts.GetContent, iOS: PHPickerViewController).
 *  Callback receives a platform image handle string (content URI / file path), null if cancelled. */
@Composable
expect fun rememberPlatformAvatarPicker(onPicked: (String?) -> Unit): () -> Unit

/** Decode picked avatar image, EXIF-rotated, downscaled (Android: ImageCropUtils.loadBitmapFromUri
 *  BitmapFactory+ExifInterface, iOS: UIImage/CGImageSource). Null on failure. */
expect fun platformLoadAvatarImage(handle: String, maxDimension: Int = 2048): ImageBitmap?

/** Circular crop of a decoded avatar (Android: ImageCropUtils.cropCircularBitmap Canvas/PorterDuff,
 *  iOS: UIGraphicsImageRenderer + CGContext clip). Returns encoded image bytes for upload/storage. */
expect fun platformCropCircularAvatar(
    source: ImageBitmap,
    cropCenterX: Float,
    cropCenterY: Float,
    cropRadius: Float,
    targetOutputSize: Int
): ByteArray

/** Quiet removal haptic (Android: theme performQuietRemovalHaptic(View), iOS: UIImpactFeedbackGenerator). */
@Composable
expect fun rememberPlatformRemovalHaptic(enabled: Boolean): () -> Unit
