package com.personal.vsmovtv.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.OkHttpClient

/**
 * Wraps OkHttpDataSource to transparently strip fake PNG headers prepended to
 * MPEG-TS segments (e.g. `file-tiktok_1.png` on streamvsmov.com CDNs).
 */
@OptIn(UnstableApi::class)
class PngStrippingDataSource(
    private val upstream: DataSource
) : DataSource {

    private var isPngSegment = false
    private var headerStripped = false
    private val pending = ByteArray(1024)
    private var pendingStart = 0
    private var pendingEnd = 0

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val path = dataSpec.uri.path.orEmpty().lowercase()
        isPngSegment = path.endsWith(".png")
        headerStripped = false
        pendingStart = 0
        pendingEnd = 0
        return upstream.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0

        if (pendingStart < pendingEnd) {
            val avail = pendingEnd - pendingStart
            val toCopy = minOf(avail, length)
            System.arraycopy(pending, pendingStart, buffer, offset, toCopy)
            pendingStart += toCopy
            return toCopy
        }

        if (isPngSegment && !headerStripped) {
            headerStripped = true
            var filled = 0
            while (filled < 512) {
                val n = upstream.read(pending, filled, pending.size - filled)
                if (n == C.RESULT_END_OF_INPUT) break
                filled += n
                if (filled >= 220) break
            }
            if (filled == 0) return C.RESULT_END_OF_INPUT

            val tsOffset = findTsSyncOffset(pending, filled)
            pendingStart = tsOffset
            pendingEnd = filled

            if (pendingStart < pendingEnd) {
                val toCopy = minOf(pendingEnd - pendingStart, length)
                System.arraycopy(pending, pendingStart, buffer, offset, toCopy)
                pendingStart += toCopy
                return toCopy
            }
        }

        return upstream.read(buffer, offset, length)
    }

    private fun findTsSyncOffset(buf: ByteArray, len: Int): Int {
        val hasFakePng = len >= 4 && (
            (buf[0] == 0x3F.toByte() && buf[1] == 0x50.toByte() && buf[2] == 0x4E.toByte() && buf[3] == 0x47.toByte()) ||
            (buf[0] == 0x89.toByte() && buf[1] == 0x50.toByte() && buf[2] == 0x4E.toByte() && buf[3] == 0x47.toByte())
        )
        if (!hasFakePng) return 0

        // Look for MPEG-TS sync byte 0x47 followed by another 0x47 188 bytes later
        for (i in 4 until len) {
            if (buf[i] == 0x47.toByte()) {
                if (i + 188 < len) {
                    if (buf[i + 188] == 0x47.toByte()) return i
                } else {
                    return i
                }
            }
        }
        return 0
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        upstream.close()
    }

    class Factory(
        client: OkHttpClient,
        userAgent: String,
        referer: String
    ) : DataSource.Factory {
        private val okHttpFactory = OkHttpDataSource.Factory(client)
            .setUserAgent(userAgent)
            .setDefaultRequestProperties(mapOf("Referer" to referer))

        override fun createDataSource(): DataSource {
            return PngStrippingDataSource(okHttpFactory.createDataSource())
        }
    }
}
