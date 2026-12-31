// TAVRO iOS AtomicTextFilePort actual (sascio). Compile/device
// UNVERIFIED in staging; CI at the pushed head is the gate.
//
// Same file contract as Android: bare TavroStorageIdentity name under
// filesDir (app Documents via CorePaths from the Swift shell, as
// IosCustomAvatarStore), UTF-8 JSON, atomic replace. iOS has no
// AtomicFile/.bak mechanism, so writeToFile(atomically = true)
// (temp + rename by Foundation) is the atomicity story and there is
// no .bak sibling to recover — a torn write keeps the previous file,
// which is the property the port contract actually needs. Only the
// bare file name is ever persisted anywhere, never the absolute
// path (iOS container UUID changes across installs).
//
// Binds nothing into DI (S6a held), entry install held, secret
// migration OFF (headers stay in metadata as shipped, never logged),
// no draft_* identity.
package com.tavro.core

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.dataWithBytes
import platform.Foundation.writeToFile

@OptIn(ExperimentalForeignApi::class)
class IosAtomicTextFilePort(
    private val filesDir: String,
    override val fileName: String,
) : AtomicTextFilePort {
    init {
        requireJsonStoreFileName(fileName)
    }

    private val path: String get() = "$filesDir/$fileName"
    private val fileManager: NSFileManager get() = NSFileManager.defaultManager

    /**
     * Null when the file does not exist (fresh install). An existing
     * but unreadable file throws (real IO failure per the port
     * contract) with no path/content in the message. Malformed UTF-8
     * decodes lossily so the store reports corrupt and preserves the
     * exact bytes before overwriting, matching the Android actual.
     */
    override fun readText(): String? {
        if (!fileManager.fileExistsAtPath(path)) return null
        val data = fileManager.contentsAtPath(path)
            ?: error("AtomicTextFilePort $fileName exists but is unreadable")
        val length = data.length.toInt()
        if (length == 0) return ""
        val bytes = data.bytes?.reinterpret<ByteVar>()?.readBytes(length)
            ?: error("AtomicTextFilePort $fileName exists but is unreadable")
        return bytes.decodeToString(throwOnInvalidSequence = false)
    }

    /** Foundation atomic write (temp + rename); filesDir created as
     *  IosCustomAvatarStore creates its dir. Empty text writes a
     *  zero-length file (addressOf(0) on an empty array is invalid,
     *  same guard as KeychainSecretStore). */
    override fun writeTextAtomically(text: String) {
        fileManager.createDirectoryAtPath(filesDir, true, null, null)
        val bytes = text.encodeToByteArray()
        val data = if (bytes.isEmpty()) {
            NSData()
        } else {
            bytes.usePinned {
                NSData.dataWithBytes(it.addressOf(0), bytes.size.toULong())
            }
        }
        check(data.writeToFile(path, atomically = true)) {
            "AtomicTextFilePort write failed for $fileName"
        }
    }

    /**
     * Copy current bytes to the .corrupt sibling via copy-to-temp +
     * move, so an interrupted preserve cannot leave a partial
     * .corrupt that then blocks re-preservation as ALREADY_PRESERVED.
     * Existing sibling never clobbered; failure is FAILED and the
     * store then refuses to overwrite (Expert AE decision).
     */
    override fun preserveCorruptCopy(
        backupFileName: String,
    ): CorruptPreserveResult {
        val siblingPath =
            "$filesDir/${requireBareSiblingName(backupFileName, fileName)}"
        if (fileManager.fileExistsAtPath(siblingPath)) {
            return CorruptPreserveResult.ALREADY_PRESERVED
        }
        if (!fileManager.fileExistsAtPath(path)) {
            return CorruptPreserveResult.NO_SOURCE
        }
        val tempPath = "$siblingPath.tmp"
        fileManager.removeItemAtPath(tempPath, null)
        if (!fileManager.copyItemAtPath(path, tempPath, null)) {
            return CorruptPreserveResult.FAILED
        }
        if (fileManager.moveItemAtPath(tempPath, siblingPath, null)) {
            return CorruptPreserveResult.PRESERVED
        }
        fileManager.removeItemAtPath(tempPath, null)
        return if (fileManager.fileExistsAtPath(siblingPath)) {
            CorruptPreserveResult.ALREADY_PRESERVED
        } else {
            CorruptPreserveResult.FAILED
        }
    }
}

actual fun createAtomicTextFilePort(
    paths: CorePaths,
    fileName: String,
): AtomicTextFilePort = IosAtomicTextFilePort(paths.filesDir, fileName)
