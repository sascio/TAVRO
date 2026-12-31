// Room DAO interfaces slice (Expert AU, sascio). Compile UNVERIFIED in
// staging; exact-head CI is the gate.
//
// Shipped :app DownloadAuthContextDao ported verbatim to commonMain,
// whole surface (REPLACE insert / getByDownloadId / deleteByDownloadId /
// clearAll on download_auth_context), so the rewire deletes the :app
// copy in the same change. No clock default existed here, so no
// signature change at all. headersJson may carry Authorization values
// as shipped: never log it, and do not move it into the SecretStore in
// this slice (secret migration held; that would orphan in-flight
// download resumes).
//
// Nothing opens, creates or wires a database: no builder, no driver, no
// migration, no DI (S6a), no entry install; :app AppDatabase remains
// sole owner of tavro_database until the rewire.
package com.tavro.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface DownloadAuthContextDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DownloadAuthContextEntity)

    @Query("SELECT * FROM download_auth_context WHERE downloadId = :downloadId")
    suspend fun getByDownloadId(downloadId: String): DownloadAuthContextEntity?

    @Query("DELETE FROM download_auth_context WHERE downloadId = :downloadId")
    suspend fun deleteByDownloadId(downloadId: String)

    @Query("DELETE FROM download_auth_context")
    suspend fun clearAll()
}
