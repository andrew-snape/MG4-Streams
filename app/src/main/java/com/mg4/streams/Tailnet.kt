package com.mg4.streams

import android.content.Context
import android.content.SharedPreferences
import com.mg4.streams.tailnet.mg4tailnet.Mg4tailnet
import com.mg4.streams.tailnet.mg4tailnet.Node
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Tailscale relay. The car modem reaches the internet through Germany, so Australian stations
 * (StreamTheWorld, Seven) refuse it. This runs a Tailscale node inside the app (Go, tsnet: no VPN
 * permission) with a loopback HTTP proxy, and sends the app's HTTP traffic through an exit node at
 * home, so stations see the home address in Australia.
 *
 * All HTTP in the app (ExoPlayer, playlists, logos, guide, updates, Network check) goes through
 * HttpURLConnection, which asks the default [ProxySelector]. [Selector] answers with the proxy only
 * while the node is running, the exit node is online and the mode applies to the current
 * connection; otherwise DIRECT, so a hotspot keeps working if the relay is down.
 *
 * Go calls block (network, Tailscale's local API): never call [node] methods on the UI thread.
 */
object Tailnet {

    enum class Mode(val key: String, val label: String) {
        OFF("off", "Off"),
        CAR("car", "On car internet only"),
        ALWAYS("always", "Always");

        companion object {
            fun of(key: String?) = values().firstOrNull { it.key == key } ?: OFF
        }
    }

    data class Status(
        val state: String = "Stopped",
        val loginUrl: String = "",
        val error: String = "",
        val self: String = "",
        val exitNode: String = "",
        val exitOnline: Boolean = false,
        val proxyPort: Int = 0,
    ) {
        val running get() = state == "Running"
        val usable get() = running && exitNode.isNotEmpty() && exitOnline && proxyPort > 0
    }

    data class ExitNode(val name: String, val ip: String, val online: Boolean, val active: Boolean)

    private const val PREF_MODE = "tailnet_mode"
    private const val PREF_EXIT = "tailnet_exit"
    private const val HOSTNAME = "mg4-streams"
    private const val POLL_MS = 3_000L
    /** While the relay is starting: a station is waiting for it, so notice at once when it's up. */
    private const val START_POLL_MS = 500L
    /** How long after starting to look that often. */
    private const val START_POLL_FOR_MS = 60_000L
    /** A wait shorter than this isn't worth a message. */
    private const val TELL_AFTER_MS = 750L

    /** One thread for every Go call, so they never overlap or block the UI. */
    private val thread = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "tailnet").apply { isDaemon = true } }
    private var polling = false

    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences
    private var node: Node? = null
    private var installed = false

    @Volatile var status = Status()
        private set
    /** Times Android replaced our default [ProxySelector] and [ensureSelector] put it back. */
    @Volatile var selectorResets = 0
        private set
    /** Connection the head unit is using, refreshed with the status (for [Mode.CAR]). */
    @Volatile private var onCarInternet = false

    val mode: Mode get() = Mode.of(prefs.getString(PREF_MODE, null))
    val exitNodeName: String get() = prefs.getString(PREF_EXIT, "").orEmpty()

    /** When the head unit last came online (monotonic ms), or 0 while offline. */
    @Volatile private var onlineSince = 0L

    /** True while the app's requests go through the relay on the current connection. */
    val inUse: Boolean get() = installed && status.usable && appliesTo(mode, onCarInternet)

    private fun appliesTo(mode: Mode, car: Boolean) = when (mode) {
        Mode.OFF -> false
        Mode.CAR -> car
        Mode.ALWAYS -> true
    }

    /**
     * Holds a stream's request while the relay is still starting, for at most [START_WAIT_MS]
     * after the head unit came online. At car start the last station used to go out directly,
     * through Germany, and be refused. Blocking: the player calls it on its loading thread.
     */
    fun awaitReady() {
        if (!installed || mode == Mode.OFF || status.usable) return
        val began = now()
        var told = false
        try {
            while (true) {
                val kind = NetKind.current(app)
                noteOnline(kind)
                val since = onlineSince
                val online = if (since == 0L) -1L else now() - since
                if (!shouldWait(mode, kind, status, exitNodeName, online, runningFor())) break
                if (!told && now() - began >= TELL_AFTER_MS) {
                    told = true
                    onWaiting?.invoke(true)
                }
                Thread.sleep(100)
            }
        } finally {
            if (told) onWaiting?.invoke(false)
        }
        val waited = now() - began
        if (waited >= 250) PlayLog.add("Waited $waited ms for the relay: ${if (status.usable) "ready" else "not ready (${status.state}), going direct"}")
    }

    /** Told (on a loading thread) when a stream starts and stops waiting for the relay. */
    @Volatile var onWaiting: ((Boolean) -> Unit)? = null

    /**
     * [onlineMs]: how long the head unit has been online; negative while offline.
     * [runningMs]: how long Tailscale has been running. If the exit node still isn't there after
     * [EXIT_GRACE_MS], it probably isn't coming, so the station stops waiting for it.
     */
    internal fun shouldWait(
        mode: Mode, kind: NetKind, status: Status, exitNode: String, onlineMs: Long, runningMs: Long = 0,
    ): Boolean =
        kind != NetKind.NONE && appliesTo(mode, kind == NetKind.CAR) &&
            !status.usable && exitNode.isNotEmpty() && status.state !in CANT_START &&
            onlineMs in 0 until START_WAIT_MS && !(status.running && runningMs >= EXIT_GRACE_MS)

    @Synchronized
    private fun noteOnline(kind: NetKind) {
        if (kind == NetKind.NONE) onlineSince = 0L else if (onlineSince == 0L) onlineSince = now()
    }

    private fun now() = System.nanoTime() / 1_000_000

    /** States that need the user, so waiting won't help. */
    private val CANT_START = setOf("NeedsLogin", "NeedsMachineAuth", "Error")
    internal const val START_WAIT_MS = 20_000L
    internal const val EXIT_GRACE_MS = 5_000L

    /** When Tailscale was first seen running (monotonic ms), or 0 while it isn't. */
    @Volatile private var runningSince = 0L

    private fun runningFor(): Long = runningSince.let { if (it == 0L) 0L else now() - it }

    /** Call from every entry point (activity, service). Starts the node if the relay is on. */
    @Synchronized
    fun install(context: Context) {
        if (installed) return
        installed = true
        app = context.applicationContext
        prefs = app.getSharedPreferences("mg4_streams", Context.MODE_PRIVATE)
        ensureSelector()
        if (mode != Mode.OFF) thread.execute { startQuietly() }
    }

    /**
     * Android puts its own default [ProxySelector] back whenever the system proxy settings are
     * re-sent to the app (android.net.Proxy.setHttpProxySystemProperty), which silently sends
     * everything direct again. Re-checked on every status poll, before the player opens a stream
     * and in Network check.
     */
    @Synchronized
    fun ensureSelector() {
        val current = ProxySelector.getDefault()
        if (current is Selector) return
        if (selectorWasSet) selectorResets++
        ProxySelector.setDefault(Selector(current))
        selectorWasSet = true
    }
    private var selectorWasSet = false

    /** True while the app's HTTP is actually asking [Selector]. */
    val selectorActive: Boolean get() = ProxySelector.getDefault() is Selector

    /** The loopback proxy, whether or not the selector would use it (for Network check's own test). */
    fun proxyOrNull(): Proxy? = status.proxyPort.takeIf { it > 0 }?.let {
        Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", it))
    }

    fun setMode(newMode: Mode) {
        prefs.edit().putString(PREF_MODE, newMode.key).apply()
        if (newMode != Mode.OFF) thread.execute { startQuietly() }
        // Off keeps the node signed in but idle: the selector stops using it at once.
    }

    /** Requests a sign-in link; it shows up in [status] as loginUrl. */
    fun login(done: (String?) -> Unit) = call(done) { it.login() }

    /** Signs in with an auth key (e.g. read from a file on a USB stick). */
    fun loginWithKey(key: String, done: (String?) -> Unit) = call(done) { it.loginWithKey(key) }

    fun logout(done: (String?) -> Unit) = call(done) { it.logout() }

    fun setExitNode(name: String, done: (String?) -> Unit) = call(done) {
        it.setExitNode(name)
        prefs.edit().putString(PREF_EXIT, name).apply()
    }

    fun exitNodes(done: (List<ExitNode>, String?) -> Unit) {
        thread.execute {
            val result = runCatching {
                val array = JSONArray(ensureStarted().exitNodes())
                (0 until array.length()).map { i ->
                    val o = array.getJSONObject(i)
                    ExitNode(o.optString("name"), o.optString("ip"), o.optBoolean("online"), o.optBoolean("active"))
                }
            }
            done(result.getOrDefault(emptyList()), result.exceptionOrNull()?.let(::describe))
        }
    }

    /** One line for Network check. */
    fun describeForNetCheck(): String {
        if (mode == Mode.OFF) return "off"
        val s = status
        val via = if (s.exitNode.isEmpty()) "no exit node chosen"
        else "exit node ${s.exitNode} ${if (s.exitOnline) "online" else "offline"}"
        val why = when {
            !s.running -> "node is ${s.state}"
            s.exitNode.isEmpty() -> "no exit node active in Tailscale"
            !s.exitOnline -> "exit node offline"
            s.proxyPort <= 0 -> "local proxy not running"
            else -> ""
        }
        val used = when {
            !s.usable -> "not in use ($why)"
            mode == Mode.CAR && !onCarInternet -> "not in use on this connection"
            else -> "in use"
        }
        val selector = if (selectorActive) "" else ", app proxy setting was reset"
        val resets = if (selectorResets > 0) ", proxy setting restored $selectorResets time(s)" else ""
        val error = if (s.error.isNotEmpty()) ", error: ${s.error}" else ""
        return "${mode.label.lowercase()}, ${s.state}, $via, $used$selector$resets$error"
    }

    private fun call(done: (String?) -> Unit, block: (Node) -> Unit) {
        thread.execute {
            val error = runCatching { block(ensureStarted()) }.exceptionOrNull()?.let(::describe)
            refresh()
            done(error)
        }
    }

    /**
     * For fire-and-forget starts: the executor would swallow the error, and the relay dialog is
     * the only diagnostic on the head unit, so the reason goes into [status].
     */
    private fun startQuietly() {
        runCatching { ensureStarted() }.onFailure { status = Status(state = "Error", error = describe(it)) }
    }

    /** On [thread] only. Throws if the library or the node can't start (shown as the error). */
    private fun ensureStarted(): Node {
        node?.let { return it }
        val dir = File(app.filesDir, "tailnet").absolutePath
        val n = Mg4tailnet.newNode(dir, HOSTNAME)
        try {
            n.start()
            n.startProxy()
        } catch (t: Throwable) {
            // Release the state directory, so a retry doesn't run a second node on it.
            runCatching { n.close() }
            throw t
        }
        node = n
        if (!polling) {
            polling = true
            startedAt = now()
            PlayLog.add("Relay starting")
            poll()
        }
        return n
    }

    /** When the node was started (monotonic ms). */
    private var startedAt = 0L

    /** On [thread]: refreshes the status, then again after [pollDelay]. */
    private fun poll() {
        refresh()
        thread.schedule({ poll() }, pollDelay(mode, status, now() - startedAt), TimeUnit.MILLISECONDS)
    }

    internal fun pollDelay(mode: Mode, status: Status, sinceStartMs: Long): Long =
        if (mode != Mode.OFF && !status.usable && status.state !in CANT_START && sinceStartMs < START_POLL_FOR_MS) START_POLL_MS
        else POLL_MS

    /** Never throws: an exception would end the polling. */
    private fun refresh() {
        runCatching { ensureSelector() }
        val before = inUse
        val kind = runCatching { NetKind.current(app) }.getOrDefault(NetKind.NONE)
        onCarInternet = kind == NetKind.CAR
        noteOnline(kind)
        val n = node ?: return
        status = runCatching {
            val o = JSONObject(n.status())
            Status(
                state = o.optString("state", "Stopped"),
                loginUrl = o.optString("loginURL"),
                error = o.optString("error"),
                self = o.optString("self"),
                exitNode = o.optString("exitNode"),
                exitOnline = o.optBoolean("exitOnline"),
                proxyPort = o.optInt("proxyPort"),
            )
        }.getOrElse { Status(state = "Error", error = describe(it)) }
        val s = status
        if (!s.running) runningSince = 0L else if (runningSince == 0L) runningSince = now()
        applyExitNode(n, s)
        val step = "${s.state}, exit node ${if (s.exitNode.isEmpty()) "not known yet" else if (s.exitOnline) "online" else "offline"}"
        if (step != loggedStep) {
            loggedStep = step
            PlayLog.add("Relay: $step")
        }
        if (inUse != before) PlayLog.add(if (inUse) "Relay now in use" else "Relay no longer in use (${status.state})")
    }

    /**
     * tsnet starts with fresh settings every time, so the exit node has to be chosen again on each
     * start. That only works once the list of computers has arrived, so it's tried on every poll
     * until it's active. On [thread] only.
     */
    private fun applyExitNode(n: Node, s: Status) {
        val name = exitNodeName
        if (!s.running || s.exitNode.isNotEmpty() || name.isEmpty()) return
        val error = runCatching { n.setExitNode(name) }.exceptionOrNull() ?: return
        if (!exitErrorLogged && runningFor() >= EXIT_GRACE_MS) {
            exitErrorLogged = true
            PlayLog.add("Relay: couldn't choose the exit node: ${describe(error)}")
        }
    }
    private var exitErrorLogged = false

    /** The relay's last state in [PlayLog], so a report shows which step was slow. */
    private var loggedStep = ""

    private fun describe(t: Throwable): String = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName

    /** Chooses the relay proxy per request; see the class comment. */
    private class Selector(private val fallback: ProxySelector?) : ProxySelector() {
        override fun select(uri: URI?): List<Proxy> {
            val scheme = uri?.scheme?.lowercase()
            val host = uri?.host?.lowercase()
            val s = status
            val use = (scheme == "http" || scheme == "https") && host != null &&
                host != "localhost" && !host.startsWith("127.") && s.usable &&
                appliesTo(mode, onCarInternet)
            if (use) return listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", s.proxyPort)))
            return fallback?.select(uri) ?: listOf(Proxy.NO_PROXY)
        }

        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {
            fallback?.connectFailed(uri, sa, ioe)
        }
    }
}
