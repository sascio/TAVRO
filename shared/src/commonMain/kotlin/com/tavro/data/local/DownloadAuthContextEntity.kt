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

/**
 * Persisted authentication and scraper context for in-flight and resumable downloads.
 * Hoists custom headers (Referer, Origin, Authorization tokens) and stream metadata into Room
 * so downloads can survive process death and refresh expired tokens seamlessly.
 * headersJson may carry Authorization values as shipped: never log it, and
 * do not move it into the SecretStore in this slice (secret migration held).
 */
@Entity(tableName = "download_auth_context")
data class DownloadAuthContextEntity(
    @PrimaryKey
    val downloadId: String,
    val headersJson: String,
    val scraperId: String? = null,
    val mediaType: String? = null,
    val videoId: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val updatedAt: Long = 0L /* was System.currentTimeMillis(); caller/clock sets */
)
