package com.example.video

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

enum class VideoDurationCategory {
    LONG_OVER_4_MIN,
    SHORT_OR_STANDARD,
    PROBING
}

data class VideoItem(
    val id: String,
    val title: String,
    val uri: Uri,
    val durationMs: Long,
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = 0L,
    val mimeType: String = "",
    val sourceLabel: String = "Picked Video",
    val resumePositionMs: Long = 0L
) {
    fun isLongVideo(thresholdMs: Long = VideoDurationDetector.DEFAULT_LONG_THRESHOLD_MS): Boolean {
        return VideoDurationDetector.isLongVideo(durationMs, thresholdMs)
    }

    fun category(thresholdMs: Long = VideoDurationDetector.DEFAULT_LONG_THRESHOLD_MS): VideoDurationCategory {
        return VideoDurationDetector.classifyDuration(durationMs, thresholdMs)
    }

    val resolutionLabel: String
        get() = if (width > 0 && height > 0) "${width}x${height}" else "Auto"
}

/**
 * Detects real video durations and identifies videos longer than 4 minutes (> 240,000 ms)
 * using Play-Policy-compliant Android Photo Picker, Storage Access Framework (SAF),
 * MediaStore scoped queries, and MediaMetadataRetriever + live Media3 ExoPlayer telemetry.
 */
object VideoDurationDetector {

    private const val TAG = "VideoDurationDetector"

    /** 4 minutes = 240,000 milliseconds. Videos strictly > 240,000 ms are flagged as > 4 min. */
    const val DEFAULT_LONG_THRESHOLD_MS: Long = 4L * 60L * 1000L

    private val VIDEO_EXTENSIONS = setOf(
        "mp4", "mkv", "webm", "mov", "avi", "m4v", "ts", "3gp", "flv", "wmv", "m3u8", "mpd"
    )

    fun isLongVideo(
        durationMs: Long,
        thresholdMs: Long = DEFAULT_LONG_THRESHOLD_MS
    ): Boolean = durationMs > thresholdMs

    fun classifyDuration(
        durationMs: Long,
        thresholdMs: Long = DEFAULT_LONG_THRESHOLD_MS
    ): VideoDurationCategory = when {
        durationMs < 0L -> VideoDurationCategory.PROBING
        durationMs > thresholdMs -> VideoDurationCategory.LONG_OVER_4_MIN
        else -> VideoDurationCategory.SHORT_OR_STANDARD
    }

    fun filterVideos(
        videos: List<VideoItem>,
        onlyLongVideos: Boolean,
        thresholdMs: Long = DEFAULT_LONG_THRESHOLD_MS
    ): List<VideoItem> {
        return if (onlyLongVideos) {
            videos.filter { it.isLongVideo(thresholdMs) }
        } else {
            videos
        }
    }

    fun countLongVideos(
        videos: List<VideoItem>,
        thresholdMs: Long = DEFAULT_LONG_THRESHOLD_MS
    ): Int = videos.count { it.isLongVideo(thresholdMs) }

    fun formatDuration(durationMs: Long): String {
        if (durationMs < 0L) return "--:--"
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatFileSize(sizeBytes: Long): String {
        if (sizeBytes <= 0L) return "--"
        val mb = sizeBytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(Locale.US, "%.2f GB", mb / 1024.0)
        } else {
            String.format(Locale.US, "%.1f MB", mb)
        }
    }

    fun inferTitleFromUri(uri: Uri): String {
        val segment = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
        if (!segment.isNullOrBlank()) return segment
        val host = uri.host
        return if (!host.isNullOrBlank()) "Stream ($host)" else "Video Stream"
    }

    fun isVideoFile(name: String?, mimeType: String?): Boolean {
        if (mimeType != null && (
                mimeType.startsWith("video/", ignoreCase = true) ||
                    mimeType.equals("application/x-mpegURL", ignoreCase = true) ||
                    mimeType.equals("application/vnd.apple.mpegurl", ignoreCase = true) ||
                    mimeType.equals("application/dash+xml", ignoreCase = true)
                )
        ) {
            return true
        }
        val ext = name?.substringAfterLast('.', "")?.lowercase(Locale.US) ?: return false
        return ext in VIDEO_EXTENSIONS
    }

    suspend fun inspectVideoUri(
        context: Context,
        uri: Uri,
        sourceLabel: String = "Picked Video",
        knownTitle: String? = null,
        knownSizeBytes: Long = 0L,
        knownMimeType: String = ""
    ): VideoItem = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        tryTakePersistablePermission(resolver, uri)

        var displayName = knownTitle ?: inferTitleFromUri(uri)
        var sizeBytes = knownSizeBytes
        var mimeType = knownMimeType

        if (ContentResolver.SCHEME_CONTENT == uri.scheme) {
            try {
                resolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) {
                            cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let {
                                displayName = it
                            }
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            sizeBytes = cursor.getLong(sizeIdx)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to query OpenableColumns for $uri", e)
            }
            if (mimeType.isBlank()) {
                mimeType = try {
                    resolver.getType(uri).orEmpty()
                } catch (_: Exception) {
                    ""
                }
            }
        }

        var durationMs = -1L
        var width = 0
        var height = 0
        var detectedMime = mimeType

        val retriever = MediaMetadataRetriever()
        try {
            val isRemoteHttp = uri.scheme.equals("http", ignoreCase = true) ||
                uri.scheme.equals("https", ignoreCase = true)
            if (isRemoteHttp) {
                // Skip synchronous network probe on adaptive manifests; ExoPlayer reports live duration cleanly on ready.
                val lower = uri.toString().lowercase(Locale.US)
                if (!lower.contains(".m3u8") && !lower.contains(".mpd")) {
                    retriever.setDataSource(uri.toString(), emptyMap())
                }
            } else {
                retriever.setDataSource(context, uri)
            }

            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.let { if (it >= 0L) durationMs = it }

            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()
                ?.let { width = it }

            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()
                ?.let { height = it }

            if (detectedMime.isBlank()) {
                detectedMime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE).orEmpty()
            }

            if (knownTitle.isNullOrBlank() && displayName == inferTitleFromUri(uri)) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() }
                    ?.let { displayName = it }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Metadata retriever skipped or fallback to ExoPlayer for $uri: ${e.message}")
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {}
        }

        val resumeMs = VideoPlaybackPositionStore(context).getPosition(uri.toString())

        VideoItem(
            id = uri.toString(),
            title = displayName,
            uri = uri,
            durationMs = durationMs,
            width = width,
            height = height,
            sizeBytes = sizeBytes,
            mimeType = detectedMime,
            sourceLabel = sourceLabel,
            resumePositionMs = resumeMs
        )
    }

    /**
     * Scans a user-granted SAF folder (local storage or USB drive attached to TV)
     * without requiring broad storage permissions, returning all videos and their durations.
     */
    suspend fun scanDocumentTreeForVideos(
        context: Context,
        treeUri: Uri,
        maxDepth: Int = 3,
        maxItems: Int = 60
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        tryTakePersistablePermission(resolver, treeUri)

        val rootDocId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (e: Exception) {
            Log.e(TAG, "Invalid tree URI: $treeUri", e)
            return@withContext emptyList()
        }

        val results = mutableListOf<VideoItem>()
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(rootDocId to 0)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )

        while (queue.isNotEmpty() && results.size < maxItems) {
            val (docId, depth) = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            try {
                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                    while (cursor.moveToNext() && results.size < maxItems) {
                        val childId = if (idCol >= 0) cursor.getString(idCol) else continue
                        val childName = if (nameCol >= 0) cursor.getString(nameCol) else null
                        val childMime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                        val childSize = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L

                        if (DocumentsContract.Document.MIME_TYPE_DIR == childMime) {
                            if (depth < maxDepth) {
                                queue.add(childId to (depth + 1))
                            }
                        } else if (isVideoFile(childName, childMime)) {
                            val itemUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                            val item = inspectVideoUri(
                                context = context,
                                uri = itemUri,
                                sourceLabel = "Folder / USB",
                                knownTitle = childName,
                                knownSizeBytes = childSize,
                                knownMimeType = childMime.orEmpty()
                            )
                            results.add(item)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error scanning folder node $docId", e)
            }
        }

        results.sortedByDescending { it.durationMs }
    }

    /**
     * Queries app-accessible MediaStore videos gracefully without requesting broad storage permissions.
     */
    suspend fun scanAccessibleMediaStore(
        context: Context,
        maxItems: Int = 40
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.MIME_TYPE
        )
        val sortOrder = "${MediaStore.Video.Media.DURATION} DESC"
        val items = mutableListOf<VideoItem>()
        val positionStore = VideoPlaybackPositionStore(context)

        try {
            resolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val wCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)

                while (cursor.moveToNext() && items.size < maxItems) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val title = cursor.getString(nameCol) ?: "Video #$id"
                    val durationMs = if (durCol >= 0 && !cursor.isNull(durCol)) cursor.getLong(durCol) else -1L
                    val sizeBytes = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                    val width = if (wCol >= 0 && !cursor.isNull(wCol)) cursor.getInt(wCol) else 0
                    val height = if (hCol >= 0 && !cursor.isNull(hCol)) cursor.getInt(hCol) else 0
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""

                    items.add(
                        VideoItem(
                            id = contentUri.toString(),
                            title = title,
                            uri = contentUri,
                            durationMs = durationMs,
                            width = width,
                            height = height,
                            sizeBytes = sizeBytes,
                            mimeType = mime,
                            sourceLabel = "MediaStore",
                            resumePositionMs = positionStore.getPosition(contentUri.toString())
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            Log.d(TAG, "Scoped MediaStore access restricted; use Photo Picker or Scan Folder.")
        } catch (e: Exception) {
            Log.w(TAG, "MediaStore video scan failed", e)
        }

        items
    }

    private fun tryTakePersistablePermission(resolver: ContentResolver, uri: Uri) {
        try {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {
            // Photo Picker URIs or transient grants do not always support persistable permissions; safe to ignore.
        }
    }
}

/**
 * Lightweight SharedPreferences store for saving & resuming timestamps in long (> 4 min) videos.
 */
class VideoPlaybackPositionStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun savePosition(videoId: String, positionMs: Long, durationMs: Long) {
        if (videoId.isBlank() || positionMs < 5_000L) return
        // If within the last 10 seconds of a known video, clear resume mark as completed.
        val value = if (durationMs > 0L && (durationMs - positionMs) < 10_000L) 0L else positionMs
        prefs.edit().putLong(keyFor(videoId), value).apply()
    }

    fun getPosition(videoId: String): Long {
        if (videoId.isBlank()) return 0L
        return prefs.getLong(keyFor(videoId), 0L).coerceAtLeast(0L)
    }

    fun clearPosition(videoId: String) {
        if (videoId.isBlank()) return
        prefs.edit().remove(keyFor(videoId)).apply()
    }

    private fun keyFor(videoId: String): String = "pos_${videoId.hashCode()}"

    companion object {
        private const val PREFS_NAME = "aura_video_playback_positions"
    }
}
