// TAVRO Android AtomicTextFilePort actual (sascio). Compile
// UNVERIFIED in staging; CI at the pushed head is the gate.
//
// Delegates to androidx.core.util.AtomicFile exactly as the shipped
// :app stores do (AtomicJsonStore for user_playlists.json,
// DownloadRepository.atomicMetadataFile for download_metadata.json),
// so .bak recovery and startWrite/finishWrite/failWrite semantics are
// identical to the files already on user devices — the shared store
// can take over the same files without a format or recovery change.
// Dep: libs.androidx.core.ktx is already an androidMain dependency
// (PlatformStores.android / ThemePlatform), no build change needed.
//
// No Context: CorePaths.filesDir is enough, so unlike the named KV
// stores this actual needs no registerTavroAndroidContext and cannot
// trip the duplicate tavro_settings DataStore delegate (entry
// install stays held). Binds nothing into DI (S6a held); secret
// migration OFF; headers in metadata never logged.
package com.tavro.core

import androidx.core.util.AtomicFile
import java.io.File

class AndroidAtomicTextFilePort(
    filesDir: String,
    override val fileName: String,
) : AtomicTextFilePort {
    private val baseFile = File(filesDir, requireJsonStoreFileName(fileName))
    private val atomicFile = AtomicFile(baseFile)
    private val backupFile = File(baseFile.parentFile, "$fileName.bak")

    /**
     * Null when neither base nor .bak exists (fresh install). When a
     * .bak exists AtomicFile.readFully recovers it transparently
     * (renames it over the base), as shipped. Malformed UTF-8 decodes
     * lossily (replacement chars) so JsonListFileStore reports the
     * file corrupt and preserves the exact on-disk bytes before any
     * overwrite, instead of readText throwing — shipped
     * AtomicJsonStore likewise caught decode failure to default.
     */
    override fun readText(): String? {
        if (!baseFile.exists() && !backupFile.exists()) return null
        val bytes = try {
            atomicFile.readFully()
        } catch (e: Exception) {
            // Mirror DownloadRepository.loadPersistedMetadata: fall
            // back to a plain base read; if that fails too it is a
            // real IO failure and propagates per the port contract.
            if (baseFile.exists()) baseFile.readBytes() else throw e
        }
        return bytes.decodeToString(throwOnInvalidSequence = false)
    }

    /** AtomicFile temp+rename; parent dirs created as shipped
     *  AtomicJsonStore.writeLocked does. failWrite on any error so a
     *  torn write leaves the previous file (or its .bak) intact. */
    override fun writeTextAtomically(text: String) {
        baseFile.parentFile?.mkdirs()
        val out = atomicFile.startWrite()
        try {
            out.write(text.encodeToByteArray())
            out.flush()
            atomicFile.finishWrite(out)
        } catch (t: Throwable) {
            atomicFile.failWrite(out)
            throw t
        }
    }

    /**
     * Copy current bytes (post .bak recovery, so the bytes preserved
     * are the bytes load() judged corrupt) to the .corrupt sibling
     * via temp+rename. Existing sibling is never clobbered
     * (ALREADY_PRESERVED, earliest bytes win — Expert AE decision);
     * any IO failure is FAILED and the store then refuses to write.
     */
    override fun preserveCorruptCopy(
        backupFileName: String,
    ): CorruptPreserveResult {
        val sibling = File(
            baseFile.parentFile,
            requireBareSiblingName(backupFileName, fileName),
        )
        if (sibling.exists()) return CorruptPreserveResult.ALREADY_PRESERVED
        if (!baseFile.exists() && !backupFile.exists()) {
            return CorruptPreserveResult.NO_SOURCE
        }
        val bytes = try {
            atomicFile.readFully()
        } catch (e: Exception) {
            try {
                if (baseFile.exists()) baseFile.readBytes()
                else return CorruptPreserveResult.FAILED
            } catch (fallback: Exception) {
                return CorruptPreserveResult.FAILED
            }
        }
        val temp = File(baseFile.parentFile, "$backupFileName.tmp")
        return try {
            baseFile.parentFile?.mkdirs()
            temp.writeBytes(bytes)
            if (temp.renameTo(sibling)) {
                CorruptPreserveResult.PRESERVED
            } else if (sibling.exists()) {
                temp.delete()
                CorruptPreserveResult.ALREADY_PRESERVED
            } else {
                temp.delete()
                CorruptPreserveResult.FAILED
            }
        } catch (e: Exception) {
            runCatching { temp.delete() }
            CorruptPreserveResult.FAILED
        }
    }
}

actual fun createAtomicTextFilePort(
    paths: CorePaths,
    fileName: String,
): AtomicTextFilePort = AndroidAtomicTextFilePort(paths.filesDir, fileName)
