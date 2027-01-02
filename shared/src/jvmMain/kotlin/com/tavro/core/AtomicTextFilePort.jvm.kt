// TAVRO JVM AtomicTextFilePort actual (sascio). Compile UNVERIFIED
// in staging; CI at the pushed head is the gate.
//
// shared has a plain jvm {} target (jvmTest), so the expect factory
// needs a JVM actual or JVM compile fails (PlatformStores.jvm
// precedent). JVM is test/desktop only — never production
// persistence — but the semantics deliberately mirror the Android
// AtomicFile actual (base/.bak recovery, temp+rename write, .bak
// dropped after a successful write) so jvmTest exercises the same
// contract the Android/iOS actuals implement, against real files.
package com.tavro.core

import java.io.File

class JvmAtomicTextFilePort(
    filesDir: String,
    override val fileName: String,
) : AtomicTextFilePort {
    private val baseFile = File(filesDir, requireJsonStoreFileName(fileName))
    private val backupFile = File(baseFile.parentFile, "$fileName.bak")

    override fun readText(): String? {
        val source = when {
            baseFile.exists() -> baseFile
            backupFile.exists() -> backupFile
            else -> return null
        }
        return source.readBytes()
            .decodeToString(throwOnInvalidSequence = false)
    }

    override fun writeTextAtomically(text: String) {
        baseFile.parentFile?.mkdirs()
        val temp = File(baseFile.parentFile, "$fileName.tmp")
        temp.writeBytes(text.encodeToByteArray())
        if (!temp.renameTo(baseFile)) {
            // Windows renameTo refuses an existing destination
            // (shipped AtomicJsonStore notes the same); retry once
            // after deleting, still temp-first so a crash before the
            // delete keeps the old file.
            baseFile.delete()
            check(temp.renameTo(baseFile)) {
                "AtomicTextFilePort write failed for $fileName"
            }
        }
        backupFile.delete()
    }

    override fun preserveCorruptCopy(
        backupFileName: String,
    ): CorruptPreserveResult {
        val sibling = File(
            baseFile.parentFile,
            requireBareSiblingName(backupFileName, fileName),
        )
        if (sibling.exists()) return CorruptPreserveResult.ALREADY_PRESERVED
        val source = when {
            baseFile.exists() -> baseFile
            backupFile.exists() -> backupFile
            else -> return CorruptPreserveResult.NO_SOURCE
        }
        val temp = File(baseFile.parentFile, "$backupFileName.tmp")
        return try {
            baseFile.parentFile?.mkdirs()
            temp.writeBytes(source.readBytes())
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
): AtomicTextFilePort = JvmAtomicTextFilePort(paths.filesDir, fileName)
