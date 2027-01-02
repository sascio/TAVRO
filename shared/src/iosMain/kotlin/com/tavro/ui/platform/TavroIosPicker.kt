// TAVRO iosMain only. Shared UIDocumentPicker presentation for the
// picker expects (image/file/folder/avatar/export). The delegate is
// retained by the caller via remember; result is the picked URL string
// (security-scoped bookmark resolution stays with core storage).
package com.tavro.ui.platform

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTType
import platform.darwin.NSObject

class TavroDocumentPickerDelegate(
    private val onPicked: (String?) -> Unit,
) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) {
        val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
        onPicked(url?.absoluteString)
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        onPicked(null)
    }
}

@OptIn(ExperimentalForeignApi::class)
fun tavroPresentDocumentPicker(
    contentTypes: List<UTType>,
    delegate: TavroDocumentPickerDelegate,
    asCopy: Boolean = true,
) {
    val picker = UIDocumentPickerViewController(
        forOpeningContentTypes = contentTypes,
        asCopy = asCopy,
    )
    picker.delegate = delegate
    picker.allowsMultipleSelection = false
    tavroTopViewController()?.presentViewController(picker, animated = true, completion = null)
        ?: delegate.documentPickerWasCancelled(picker)
}

@OptIn(ExperimentalForeignApi::class)
fun tavroPresentExportPicker(
    fileUrl: NSURL,
    delegate: TavroDocumentPickerDelegate,
) {
    val picker = UIDocumentPickerViewController(
        forExportingURLs = listOf(fileUrl),
        asCopy = true,
    )
    picker.delegate = delegate
    tavroTopViewController()?.presentViewController(picker, animated = true, completion = null)
        ?: delegate.documentPickerWasCancelled(picker)
}

fun tavroTopViewController(): UIViewController? {
    var top = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (top?.presentedViewController != null) {
        top = top.presentedViewController
    }
    return top
}

/** Resolve an opaque picker reference (absolute URL string or plain path). */
fun tavroReferenceUrl(reference: String): NSURL? =
    NSURL.URLWithString(reference)?.takeIf { it.scheme != null }
        ?: NSURL.fileURLWithPath(reference)
