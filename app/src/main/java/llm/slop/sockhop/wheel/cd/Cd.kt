// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import llm.slop.sockhop.wheel.EventLog
import java.util.concurrent.Executors

/** CD ドライブと CD の様子（画面に出す） */
sealed interface CdState {
    /** ドライブがつながっていない */
    data object None : CdState
    /** 使ってよいか、端末が聞いている */
    data object Asking : CdState
    /** 使わせてもらえなかった */
    data object Denied : CdState
    /** CD が入っていない */
    data object NoDisc : CdState
    /** CD を読んでいる（回り始め・目次・曲名を調べる） */
    data class Reading(val what: String) : CdState
    /** 取り込める。[already] はもうカードにある */
    data class Ready(val album: CdAlbum, val already: Boolean) : CdState
    /** 取り込み中: [index] 曲目（0 から）、全体の [fraction]、いまやっていること [phase] */
    data class Importing(val album: CdAlbum, val index: Int, val fraction: Float, val phase: String = "") : CdState
    /** 取り込んだ。曲ごとの確かめの結果つき */
    data class Done(val album: CdAlbum, val results: List<RipResult>) : CdState {
        val songs get() = results.size
        val accurate get() = results.count { it.verdict == RipResult.Verdict.ACCURATE }
        val secure get() = results.count { it.verdict == RipResult.Verdict.SECURE }
        val suspicious get() = results.count { it.verdict == RipResult.Verdict.SUSPICIOUS }
    }
    data class Failed(val message: String) : CdState
}

/**
 * USB の CD ドライブから音楽の CD を取り込む（FLAC）。
 * ドライブがつながると使う許可を聞き、CD を待ち、入ったら目次を読んで MusicBrainz で曲名を調べる。
 * 取り込みは [Ripper]。ドライブとの話は1本の糸で順に
 */
object Cd {
    private const val ACTION_PERMISSION = "io.github.masahiro1216.wheelplayer.USB_PERMISSION"
    private const val POLL_MS = 2000L

    var state by mutableStateOf<CdState>(CdState.None)
        internal set
    /** カードに曲が増えた時刻（取り込みが終わった・途中で止まった。一覧を読み直す合図） */
    var importedAt by mutableLongStateOf(0L)
        internal set

    val importing get() = state is CdState.Importing

    private val usbThread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + usbThread)
    private var drive: Mmc? = null
    private var device: UsbDevice? = null
    private var watch: Job? = null
    private var importJob: Job? = null
    private lateinit var app: Application
    private val receiver = UsbReceiver()

    /** USB の抜き差しと、使う許可の答え */
    private class UsbReceiver : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val d = deviceOf(i) ?: return
            when (i.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> attached(d)
                UsbManager.ACTION_USB_DEVICE_DETACHED -> if (d.deviceName == device?.deviceName) detached()
                ACTION_PERMISSION -> answered(d, i.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false))
            }
        }
    }

    /** 画面ができたとき: 抜き差しを聞き、もうつながっているドライブを探す */
    fun start(ctx: Context) {
        app = ctx.applicationContext as Application
        val f = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(ACTION_PERMISSION)
        }
        ContextCompat.registerReceiver(app, receiver, f, ContextCompat.RECEIVER_EXPORTED)
        usb().deviceList.values.firstOrNull { Mmc.storageInterface(it) != null }?.let(::attached)
    }

    fun stop() { runCatching { app.unregisterReceiver(receiver) } }

    /** ドライブをつないで画面が開いたとき（AndroidManifest の USB_DEVICE_ATTACHED） */
    fun onIntent(i: Intent?) {
        if (i?.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) deviceOf(i)?.let(::attached)
    }

    /** 取り込みを始める（もう取り込み中なら何もしない） */
    fun import() {
        val s = state as? CdState.Ready ?: return
        val mmc = drive ?: return
        if (importJob?.isActive == true) return
        watch?.cancel()
        importJob = scope.launch {
            // 曲名を出したあとに、ドライブのボタンで別の CD に替えられていたら、読み直して新しい方を出す
            if (s.album.toc.isStillIn(mmc::toc)) Ripper(app, mmc).run(s.album)
            else { EventLog.log("cd", "the disc changed before the import"); watchDisc() }
        }
    }

    /** 取り込む前の [album] のジャケットを [jpeg] にする（選んでいる間に CD が替わっていたら何もしない） */
    fun useCover(album: CdAlbum, jpeg: ByteArray) {
        val s = state as? CdState.Ready ?: return
        if (s.album === album) state = CdState.Ready(album.withCover(jpeg), s.already)
    }

    /** 取り込みをやめる（書きかけは消す。済んだ曲は残り、一覧に出る） */
    fun cancel() {
        importJob?.cancel()
        EventLog.log("cd", "import cancelled")
    }

    /** もう一度読む（読めなかったとき） */
    fun retry() { if (drive != null) watchDisc() }

    fun eject() {
        val mmc = drive ?: return
        scope.launch {
            mmc.eject()
            EventLog.log("cd", "ejected")
            state = CdState.NoDisc
            watchDisc()
        }
    }

    /** 取り込んだあと、CD を出して次を待つ */
    internal fun finished(done: CdState.Done) {
        state = done
        songsAdded()
        drive?.eject()
        watchDisc(keep = true)
    }

    /** カードに曲が増えた: 一覧を読み直してもらう */
    internal fun songsAdded() { importedAt = System.currentTimeMillis() }

    private fun usb() = app.getSystemService(UsbManager::class.java)

    private fun deviceOf(i: Intent): UsbDevice? = IntentCompat.getParcelableExtra(i, UsbManager.EXTRA_DEVICE, UsbDevice::class.java)

    private fun attached(d: UsbDevice) {
        if (Mmc.storageInterface(d) == null || device != null) return
        device = d
        EventLog.log("cd", "usb storage attached: ${d.manufacturerName} ${d.productName}")
        if (usb().hasPermission(d)) { open(d); return }
        request(d)
    }

    /**
     * 許可の答え。前の申し込み（ロック中で画面が出ずに終わったものなど）の「だめ」が、あとから許したあとに届くことがあるので、
     * 答えより今の許可を信じる。もう開いていれば何もしない
     */
    private fun answered(d: UsbDevice, granted: Boolean) {
        if (drive != null || !(state == CdState.Asking || state == CdState.Denied)) return
        if (granted || usb().hasPermission(d)) { open(d); return }
        EventLog.log("cd", "permission denied")
        state = CdState.Denied
    }

    /** もう一度、使う許可を求める（「Allow」の行） */
    fun ask() {
        val d = device ?: return
        if (drive != null) return
        if (usb().hasPermission(d)) { open(d); return }
        request(d)
    }

    private fun request(d: UsbDevice) {
        state = CdState.Asking
        val pi = PendingIntent.getBroadcast(app, 0, Intent(ACTION_PERMISSION).setPackage(app.packageName),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        usb().requestPermission(d, pi)
    }

    private fun open(d: UsbDevice) = scope.launch {
        val mmc = Mmc.open(usb(), d)
        if (mmc == null) { state = CdState.Failed("Can't open the CD drive"); return@launch }
        val (type, name) = runCatching { mmc.inquiry() }.getOrDefault(-1 to "")
        mmc.name = name
        if (type != Mmc.TYPE_CDROM) {
            // CD ドライブではない（USB メモリなど）。カーネルに返す
            EventLog.log("cd", "not a cd drive (type $type)")
            mmc.close()
            device = null
            state = CdState.None
            return@launch
        }
        drive = mmc
        EventLog.log("cd", "cd drive opened: $name")
        watchDisc()
    }

    private fun detached() {
        EventLog.log("cd", "drive detached")
        importJob?.cancel()
        watch?.cancel()
        scope.launch {
            drive?.close()
            drive = null
            device = null
            state = CdState.None
        }
    }

    /** CD が入るのを待ち、入ったら読む。[keep] なら、今の画面（取り込み終わり）を CD が入るまで残す */
    private fun watchDisc(keep: Boolean = false) {
        watch?.cancel()
        watch = scope.launch {
            var empty = false
            while (isActive) {
                val mmc = drive ?: return@launch
                val sense = mmc.ready()
                when {
                    sense == null -> { read(mmc); return@launch }
                    sense.noDisc -> {
                        if (!keep || empty) state = CdState.NoDisc
                        empty = true
                    }
                    !keep -> state = CdState.Reading("Starting…")
                }
                delay(POLL_MS)
            }
        }
    }

    private suspend fun read(mmc: Mmc) {
        state = CdState.Reading("Reading the CD…")
        val toc = runCatching { mmc.toc() }.getOrNull()
        if (toc == null || toc.audioTracks.isEmpty()) {
            EventLog.log("cd", "no audio tracks")
            state = CdState.Failed("This isn't a music CD")
            return
        }
        EventLog.log("cd", "toc: ${toc.audioTracks.size} audio tracks, disc id ${toc.discId()}")
        state = CdState.Reading("Looking up the album…")
        val album = CdLookup(app).album(toc)
        state = CdState.Ready(album, CdFiles(app).exists(album))
    }
}
