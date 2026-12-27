package app.romevi

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.random.Random

data class MediaItem(
    val uri: Uri,
    val isVideo: Boolean,
    val albumId: String,
    val albumName: String?,
    val takenAt: Long,
)

data class Album(val id: String, val name: String?, val items: List<MediaItem>)

/** Liest ausschließlich aus dem MediaStore. Es gibt absichtlich keine schreibende Funktion. */
class MediaRepository(private val context: Context) {

    /** Alle lesbaren Medien, neueste zuerst. */
    suspend fun load(photos: Boolean, videos: Boolean): List<MediaItem> = withContext(Dispatchers.IO) {
        buildList {
            if (photos) addAll(query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, isVideo = false))
            if (videos) addAll(query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, isVideo = true))
        }.sortedByDescending { it.takenAt }
    }

    private fun query(collection: Uri, isVideo: Boolean): List<MediaItem> {
        // Die Spaltennamen sind für Bilder und Videos identisch.
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
        )
        return try {
            context.contentResolver.query(collection, projection, null, null, null)?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        val taken = cursor.getLong(3)
                        add(
                            MediaItem(
                                uri = ContentUris.withAppendedId(collection, cursor.getLong(0)),
                                isVideo = isVideo,
                                albumId = cursor.getString(1).orEmpty(),
                                albumName = cursor.getString(2),
                                // DATE_TAKEN fehlt z. B. bei Screenshots; DATE_ADDED zählt in Sekunden.
                                takenAt = if (taken > 0) taken else cursor.getLong(4) * 1000,
                            ),
                        )
                    }
                }
            }.orEmpty()
        } catch (_: SecurityException) {
            emptyList() // Berechtigung für diese Medienart fehlt oder wurde entzogen.
        }
    }
}

/** Alben, das mit den meisten Dateien zuerst. */
fun List<MediaItem>.toAlbums(): List<Album> =
    groupBy { it.albumId }
        .map { (id, items) -> Album(id, items.first().albumName, items) }
        .sortedByDescending { it.items.size }

/** Auswahl für die Kinderansicht. Derselbe [shuffleSeed] ergibt immer dieselbe Reihenfolge. */
fun List<MediaItem>.forKid(albums: Set<String>, shuffleSeed: Long?): List<MediaItem> {
    val allowed = filter { it.albumId in albums }
    return if (shuffleSeed == null) allowed else allowed.shuffled(Random(shuffleSeed))
}
