package com.ios.dialer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.PhoneLookup
import android.util.LruCache

data class Entry(
    val name: String, val number: String, val type: Int = 0, val date: Long = 0,
    val photo: String? = null
)

fun has(c: Context, p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

private val photoCache = LruCache<String, Bitmap>(150)

/** Loads a contact photo (Google or locally saved) from its content URI. Null = use default icon. */
fun loadPhoto(c: Context, uri: String): Bitmap? {
    photoCache.get(uri)?.let { return it }
    return try {
        c.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it) }
            ?.also { photoCache.put(uri, it) }
    } catch (_: Exception) { null }
}

fun loadContacts(c: Context): List<Entry> {
    if (!has(c, Manifest.permission.READ_CONTACTS)) return emptyList()
    val out = mutableListOf<Entry>()
    c.contentResolver.query(
        Phone.CONTENT_URI, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.PHOTO_THUMBNAIL_URI), null, null,
        "${Phone.DISPLAY_NAME} COLLATE NOCASE"
    )?.use {
        while (it.moveToNext()) out += Entry(it.getString(0) ?: "", it.getString(1) ?: "", photo = it.getString(2))
    }
    return out.distinctBy { it.name + it.number }
}

fun loadRecents(c: Context): List<Entry> {
    if (!has(c, Manifest.permission.READ_CALL_LOG)) return emptyList()
    val raw = mutableListOf<Entry>()
    c.contentResolver.query(
        CallLog.Calls.CONTENT_URI,
        arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE),
        null, null, "date DESC LIMIT 100"
    )?.use {
        while (it.moveToNext()) {
            val num = it.getString(1) ?: ""
            raw += Entry(it.getString(0)?.takeIf { n -> n.isNotBlank() } ?: num.ifBlank { "Unknown" }, num, it.getInt(2), it.getLong(3))
        }
    }
    val cache = HashMap<String, Pair<String?, String?>>()
    return raw.map { e ->
        if (e.number.isBlank()) e
        else {
            val (n, p) = cache.getOrPut(e.number) { lookupThumb(c, e.number) }
            e.copy(name = n ?: e.name, photo = p)
        }
    }
}

fun lookupThumb(c: Context, number: String): Pair<String?, String?> {
    if (!has(c, Manifest.permission.READ_CONTACTS) || number.isBlank()) return Pair(null, null)
    return try {
        val u = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        c.contentResolver.query(u, arrayOf(PhoneLookup.DISPLAY_NAME, PhoneLookup.PHOTO_THUMBNAIL_URI), null, null, null)?.use {
            if (it.moveToFirst()) Pair(it.getString(0), it.getString(1)) else null
        } ?: Pair(null, null)
    } catch (_: Exception) { Pair(null, null) }
}

fun lookup(c: Context, number: String): Pair<String?, Uri?> {
    if (!has(c, Manifest.permission.READ_CONTACTS) || number.isBlank()) return null to null
    val u = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
    c.contentResolver.query(u, arrayOf(PhoneLookup.DISPLAY_NAME, PhoneLookup.PHOTO_URI), null, null, null)?.use {
        if (it.moveToFirst()) return it.getString(0) to it.getString(1)?.let(Uri::parse)
    }
    return null to null
}
