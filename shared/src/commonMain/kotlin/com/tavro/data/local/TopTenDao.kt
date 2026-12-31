// Room DAO interfaces slice (Expert AU, sascio). Compile UNVERIFIED in
// staging; exact-head CI is the gate.
//
// Shipped :app TopTenDao ported verbatim to commonMain, whole surface
// (getByKey / REPLACE insertOrUpdate / deleteByKey on top_ten_cache),
// so the rewire deletes the :app copy in the same change. No clock
// default existed here, so no signature change at all.
//
// Nothing opens, creates or wires a database: no builder, no driver, no
// migration, no DI (S6a), no entry install, no secret migration; :app
// AppDatabase remains sole owner of tavro_database until the rewire.
package com.tavro.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface TopTenDao {
    @Query("SELECT * FROM top_ten_cache WHERE cacheKey = :key LIMIT 1")
    suspend fun getByKey(key: String): TopTenEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(entity: TopTenEntity)

    @Query("DELETE FROM top_ten_cache WHERE cacheKey = :key")
    suspend fun deleteByKey(key: String)
}
