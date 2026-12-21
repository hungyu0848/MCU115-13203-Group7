package com.example.wheretogo

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import com.example.wheretogo.auth.AccountDatabaseCandidateV2

class SavedTripProvider : ContentProvider() {
    private val database by lazy { AccountDatabaseCandidateV2.get(requireNotNull(context)) }

    override fun onCreate() = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val app = requireNotNull(context)
        val segments = uri.pathSegments
        val tripId = uri.lastPathSegment?.toLongOrNull()
        require(uri.authority == authority(app) && segments.size == 2 && segments[0] == "trips" &&
            tripId != null && tripId > 0) { "Invalid saved trip URI" }
        require(selection == null && selectionArgs == null && sortOrder == null &&
            (projection == null || projection.contentEquals(arrayOf(SNAPSHOT)))) { "Unsupported query options" }
        val cursor = MatrixCursor(arrayOf(SNAPSHOT), 1)
        val accountId = SavedTripViewModel.activeAccountId(app)
        if (accountId > 0) {
            database.trips().find(accountId, tripId)?.let { cursor.addRow(arrayOf(it.snapshotJson)) }
        }
        return cursor
    }

    override fun getType(uri: Uri): String = "vnd.android.cursor.item/vnd.wheretogo.trip"
    override fun insert(uri: Uri, values: ContentValues?): Uri = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()

    companion object {
        const val SNAPSHOT = "snapshot"

        fun tripUri(context: Context, tripId: Long): Uri =
            Uri.Builder().scheme("content").authority(authority(context))
                .appendPath("trips").appendPath(tripId.toString()).build()

        private fun authority(context: Context) = context.packageName + ".saved-trips"
    }
}
