package com.mg4.streams

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.IOException
import java.io.InterruptedIOException

/**
 * Wraps a stream's connection. Waits for the relay if it is still starting ([Tailnet.awaitReady]).
 *
 * With [endless] (radio streams that aren't HLS), the server closing the connection counts as an
 * error, not the end of the "song". The player then reconnects to the same station; before, it
 * moved on to the next one in the list. Only when the server gives no length: a file on a web
 * server has one and ends normally.
 */
@UnstableApi
class StreamDataSource(private val inner: DataSource, private val endless: Boolean) : DataSource {

    private var neverEnds = false
    private var host = ""

    override fun open(dataSpec: DataSpec): Long {
        neverEnds = false
        val web = dataSpec.uri.scheme.equals("http", true) || dataSpec.uri.scheme.equals("https", true)
        if (web) {
            try {
                Tailnet.awaitReady()
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw InterruptedIOException()
            }
        }
        val length = inner.open(dataSpec)
        neverEnds = endless && web && length == C.LENGTH_UNSET.toLong()
        host = dataSpec.uri.host.orEmpty()
        return length
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val n = inner.read(buffer, offset, length)
        if (n == C.RESULT_END_OF_INPUT && neverEnds) {
            PlayLog.add("$host closed the connection: reconnecting")
            throw IOException("the station closed the connection")
        }
        return n
    }

    override fun addTransferListener(transferListener: TransferListener) = inner.addTransferListener(transferListener)
    override fun getUri(): Uri? = inner.uri
    /** Must be passed on: song titles (ICY) are found through these. */
    override fun getResponseHeaders(): Map<String, List<String>> = inner.responseHeaders
    override fun close() = inner.close()
}
