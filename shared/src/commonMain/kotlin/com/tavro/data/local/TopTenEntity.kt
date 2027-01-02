// Room KMP build slice (Expert AQ, sascio). Compile UNVERIFIED in staging;
// exact-head CI is the gate. Room annotations restored verbatim from the
// shipped :app entity (table name, primary keys, indices) so the exported
// v8 schema shape is byte-identical at the SQL level (TavroRoomSchemaPin).
// Table-name literals, not TavroStorageIdentity consts: annotation values
// stay exactly as :app declares them; the identity constants mirror them.
// Fields/defaults otherwise exact from the shared model (0L clock defaults,
// caller sets). Nothing opens or wires a database here; :app AppDatabase
// remains sole owner of tavro_database until the rewire slice.
package com.tavro.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "top_ten_cache")
data class TopTenEntity(
    @PrimaryKey
    val cacheKey: String,
    val itemsJson: String,
    val fetchedAtEpochMs: Long
)
