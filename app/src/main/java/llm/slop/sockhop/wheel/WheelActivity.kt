/*
 * WheelPlayer (Sockhop fork) - https://github.com/Masahiro1216/sockhop
 * Copyright (C) 2026 Masahiro1216
 *
 * This program is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation; either version 2 of the License, or (at your option)
 * any later version.
 *
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package llm.slop.sockhop.wheel

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.key
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color as AColor
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import llm.slop.sockhop.PlaybackService
import llm.slop.sockhop.PowerMgmt
import llm.slop.sockhop.SettingsStore
import llm.slop.sockhop.PlaylistFiles
import llm.slop.sockhop.wheel.cd.Cd
import llm.slop.sockhop.wheel.cd.CdAlbum
import llm.slop.sockhop.wheel.cd.CdState
import llm.slop.sockhop.ui.Doc
import llm.slop.sockhop.ui.MusicTree
import llm.slop.sockhop.ui.Queue
import llm.slop.sockhop.ui.TagReader
import llm.slop.sockhop.ui.db.TagDb
import llm.slop.sockhop.wheel.tag.SongInfoFlow

/** 管理役アプリの PIN 画面（MENU を5秒長押しで開く） */
private const val ADMIN_PACKAGE = "io.github.masahiro1216.wheeladmin"
private const val ADMIN_PIN_ACTIVITY = "$ADMIN_PACKAGE.PinActivity"
/** 管理役から「音楽フォルダを選び直す」ときのアクション */
const val ACTION_PICK_FOLDER = "io.github.masahiro1216.wheelplayer.action.PICK_FOLDER"

/**
 * iPod 風の画面。プレーヤーの入口。
 * 再生は Sockhop の PlaybackService（MediaController 経由）、フォルダの読み込みは Sockhop の MusicTree を使う。
 * Sockhop 本来の画面（MainActivity）は消さずに残してある。
 */
class WheelActivity : ComponentActivity() {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller by mutableStateOf<MediaController?>(null)
    /** 音楽フォルダが変わった、またはカードが抜き差しされた時刻。画面側が見張って読み直す */
    private var treeChangedAt by mutableLongStateOf(0L)
    /** カードが抜かれた（読み直しを待たずに、そのカードの曲を止めるため） */
    private var cardRemovedAt by mutableLongStateOf(0L)

    private val pickRoot = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        // 管理役が一時的に開けたファイル選択画面を閉じてもらう（ロックダウン中のとき）
        AdminLink.folderDone(this, tree != null)
        if (tree == null) return@registerForActivityResult
        runCatching {
            contentResolver.takePersistableUriPermission(tree,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        val changed = MusicTree.root(this) != tree
        EventLog.log("folder", "chosen ${tree.lastPathSegment}" + if (changed) " (new)" else "")
        MusicTree.setRoot(this, tree)
        if (changed) TagDb.scan(this, tree, full = true) // Sockhop のデータベースも作り直す
        treeChangedAt = System.currentTimeMillis()
    }

    /** microSD の抜き差し。Android がカードを付け外ししたときに届く */
    private val cardReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            EventLog.log("card", (i.action ?: "").substringAfterLast('.') + " " + (i.data?.path ?: ""))
            if (i.action != Intent.ACTION_MEDIA_MOUNTED) cardRemovedAt = System.currentTimeMillis()
            treeChangedAt = System.currentTimeMillis()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AColor.TRANSPARENT, AColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AColor.TRANSPARENT, AColor.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        SettingsStore.get(this) // Rockbox の設定を読み、エンジンに渡す
        TagDb.load(this)
        Favorites.enableCounting(this) // 聴いた回数を数える
        ThemeStore.load(this)
        Visualizer.load(this)
        FeedbackSettings.load(this)
        LandscapeMode.load(this)
        Alarm.load(this)
        Alarm.schedule(this) // 電源を入れ直したあとや入れ替えのあとも、目覚ましを付け直す
        val audio = getSystemService(AudioManager::class.java)
        SleepTimer.audio = audio
        SleepTimer.alarms = getSystemService(android.app.AlarmManager::class.java)
        // 画面が消えている間は controller を外している（onStop）ので、端末に「鳴っているか」を聞き、一時停止のキーを送る
        // （鳴っている再生のセッション = プレーヤーに届く）
        SleepTimer.isPlaying = { controller?.isPlaying == true || audio.isMusicActive }
        SleepTimer.pause = {
            controller?.pause() ?: listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP).forEach {
                audio.dispatchMediaKeyEvent(android.view.KeyEvent(it, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE))
            }
        }
        Guard.load(this)
        val version = runCatching { packageManager.getPackageInfo(packageName, 0) }.getOrNull()
        EventLog.init(this, "player ${version?.versionName} (${version?.longVersionCode})")
        EqState.load(this)
        EqState.apply(SettingsStore.get(this), EqPresets[EqState.index.intValue])
        // 起動したときと出力先が変わったときに、大きすぎる音量を下げる（SafeVolume）
        if (savedInstanceState == null) SafeVolume.clamp(this)
        volumeWatch = SafeVolume.watch(this)
        registerCardReceiver() // 画面が消えている間の抜き差しも受け取る（onDestroy まで）
        // 画面が消えたらロックを掛ける（Auto Lock）
        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON) },
            Context.RECEIVER_NOT_EXPORTED)
        ArtStore.init(this) // 端末のメモリに合わせて、絵の置き場の大きさを決める
        Cd.start(this) // USB の CD ドライブの抜き差しを聞く
        Cd.onIntent(intent)
        pocket = PocketSensor(this)
        Guard.onPocketChanged = { pocket?.restart() }
        pocket?.onNearChanged = { keyHandler.removeCallbacks(screenTick); screenTick.run() }
        pocket?.beforeSleep = {
            lastTouchAt = 0L
            keptOn.markOff()
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        val firstStart = savedInstanceState == null
        val showIntro = firstStart && Intro.firstThisBoot(this)
        setContent { WithAppFont {
            androidx.compose.foundation.layout.Box {
                WheelApp(
                    controller = controller,
                    treeChangedAt = treeChangedAt,
                    cardRemovedAt = cardRemovedAt,
                    pickRoot = { runCatching { pickRoot.launch(null) }.isSuccess },
                    openAdmin = ::openAdmin,
                )
                // メニューの Visualizer で出す全画面の模様
                Visualizer.Overlay(isPlaying = { controller?.isPlaying == true }, title = ::nowPlayingTitle)
                StatusStrip.Bar() // ロックダウン中: いちばん上の行を黒くして、時刻と電池の残り
                Intro.Overlay(showIntro) // 立ち上がりのロゴ（電源を入れてから1回）
                StudyTimerAlarm() // 勉強用のタイマーが 0 になったらブルブル
                // 目覚ましが鳴っている間の画面（ロック中でも押せるよう、いちばん上）
                AlarmOverlay(onSnooze = { Alarm.snooze(this@WheelActivity) }, onStop = { Alarm.stop(this@WheelActivity) })
            }
        } }
        handlePickFolder(intent)
        handleAlarm(intent)
    }

    private var volumeWatch: android.media.AudioDeviceCallback? = null

    /** ビジュアライザーの下に出す「曲名 — アーティスト」。曲がなければ null */
    private fun nowPlayingTitle(): String? = controller?.mediaMetadata?.let { m ->
        listOfNotNull(m.title?.toString(), m.artist?.toString()).filter { it.isNotBlank() }.joinToString(" — ")
    }?.takeIf { it.isNotEmpty() }
    private var pocket: PocketSensor? = null
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_SCREEN_ON) { EventLog.log("screen", "on"); return }
            Visualizer.showing.value = false // 画面が消えたらビジュアライザーは閉じる（次に点けたら元の画面）
            val lock = Guard.autoLock.value && !Guard.locked.value
            EventLog.log("screen", "off" + if (lock) ", locked" else "")
            Guard.locked.value = Guard.lockedAfterScreenOff(Guard.autoLock.value, Guard.locked.value)
        }
    }

    /** 端末のメモリが足りなくなった（裏に回った・端末が苦しい）: 覚えている大きい絵を手放す */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            ArtStore.trim(critical = false)
            EventLog.log("memory", "trim $level")
        }
    }

    /** 端末のメモリがほとんど残っていない: 一覧の絵も手放す（本体に保存してあるので、また読める） */
    override fun onLowMemory() {
        super.onLowMemory()
        ArtStore.trim(critical = true)
        EventLog.log("memory", "low memory")
    }

    override fun onPause() {
        pocket?.stop()
        keyHandler.removeCallbacks(screenTick)
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        keptOn.forget() // 外したことを覚えておく（覚えていないと、戻ったときに付け直さない）
        super.onPause()
    }

    override fun onDestroy() {
        volumeWatch?.let { SafeVolume.unwatch(this, it) }
        runCatching { unregisterReceiver(cardReceiver) }
        runCatching { unregisterReceiver(screenOffReceiver) }
        Cd.stop()
        Guard.onPocketChanged = null
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handlePickFolder(intent)
        Cd.onIntent(intent)
        handleAlarm(intent)
    }

    /** 端末の目覚まし（[Alarm.schedule]）から来たら、画面を点けて鳴らす */
    private fun handleAlarm(i: Intent?) {
        if (i?.action != Alarm.ACTION) return
        setIntent(Intent(this, WheelActivity::class.java)) // 画面を回しても鳴らし直さない
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        // 画面が消えているときに確実に点ける（setTurnScreenOn は、もう前に出ている画面では効かないことがある）
        val flags = android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK or android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP
        runCatching {
            getSystemService(android.os.PowerManager::class.java)?.newWakeLock(flags, "wheel:alarm")?.acquire(WAKE_MS)
        }
        Alarm.fire(this)
    }

    /** 鳴り終わったら、画面を点ける設定を外す */
    internal fun alarmDone() {
        setShowWhenLocked(false)
        setTurnScreenOn(false)
    }

    /** 管理役のメニュー「音楽フォルダを選び直す」から来たら、フォルダ選びの画面を開く */
    private fun handlePickFolder(i: Intent?) {
        if (i?.action != ACTION_PICK_FOLDER) return
        setIntent(Intent(this, WheelActivity::class.java)) // 画面を回しても開き直さない
        runCatching { pickRoot.launch(MusicTree.root(this)) }
    }

    // ロックダウン中（ロックタスク）は、画面下のナビゲーションバー（戻るボタン）を隠す。
    // ロックタスクでもホームと履歴は消えるが、戻るは残るため。下端から上にスワイプすると数秒だけ出る（Android の仕様）。
    // ロックタスクに入るのは起動の少しあとなので、前に出るたびに確かめ直す
    private fun applySystemBars() {
        val locked = inLockTask(this)
        LockTaskState.locked.value = locked
        WindowCompat.getInsetsController(window, window.decorView).run {
            if (locked) {
                systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            } else {
                show(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            }
        }
    }

    override fun onResume() {
        super.onResume()
        EventLog.log("app", "shown")
        lastTouchAt = android.os.SystemClock.elapsedRealtime()
        keyHandler.removeCallbacks(screenTick)
        screenTick.run()
        applySystemBars() // 画面を戻したら、フォーカスが来るのを待たずにすぐ隠す
        pocket?.start() // ポケットの中（近接センサーが近い）では触っても効かず、続いたら眠らせる
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applySystemBars()
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        controllerFuture = future
        future.addListener({
            controller = runCatching { future.get() }.getOrNull()
            PlayerLog.attach(llm.slop.sockhop.SlopPlayer.current)
            // 再生の準備ができた → 管理役に「正常」と知らせる（更新後のヘルスチェック）
            if (controller != null) AdminLink.ready(this)
        }, MoreExecutors.directExecutor())
        // 画面を点けるたびに木を読み直すのはやめた（曲が多いと重い）。カードの抜き差しは cardReceiver が
        // 画面が消えている間も受け取る。念のため、ストレージの顔ぶれや状態が前と違うときだけ読み直す
        val v = volumes()
        if (lastVolumes != null && v != lastVolumes) treeChangedAt = System.currentTimeMillis()
        lastVolumes = v
    }

    private var lastVolumes: String? = null

    /** つながっているストレージ（microSD など）の顔ぶれと状態 */
    private fun volumes(): String = runCatching {
        getSystemService(android.os.storage.StorageManager::class.java).storageVolumes
            .map { "${it.uuid}:${it.state}" }.sorted().joinToString()
    }.getOrDefault("")

    private fun registerCardReceiver() {
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_EJECT)
            addAction(Intent.ACTION_MEDIA_REMOVED)
            addAction(Intent.ACTION_MEDIA_BAD_REMOVAL)
            addDataScheme("file")
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(cardReceiver, f, Context.RECEIVER_EXPORTED)
        else registerReceiver(cardReceiver, f)
    }

    override fun onStop() {
        EventLog.log("app", "hidden")
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
        super.onStop()
    }

    // 右上の物理ボタンを少し長押し（LOCK_KEY_HOLD_MS）: ロックを掛ける・外す（iPod のホールドの代わり）。
    // 短く押したときは何もしない（ポケットの中で当たっても外れないように）
    private val keyHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val lockKeyHold = Runnable {
        Guard.locked.value = !Guard.locked.value
        Guard.lockToggledAt.longValue = System.currentTimeMillis()
        Guard.buzz(this, Guard.locked.value)
        EventLog.log("lock", if (Guard.locked.value) "on (side button)" else "off (side button)")
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (keyCode !in LOCK_KEYS) return super.onKeyDown(keyCode, event)
        if (event.repeatCount == 0) {
            touched()
            keyHandler.removeCallbacks(lockKeyHold)
            keyHandler.postDelayed(lockKeyHold, LOCK_KEY_HOLD_MS)
        }
        return true
    }

    override fun onKeyUp(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (keyCode !in LOCK_KEYS) return super.onKeyUp(keyCode, event)
        keyHandler.removeCallbacks(lockKeyHold)
        return true
    }

    // 画面をつけておく: 最後に触ってから SCREEN_ON_MS（5分）。再生中で Pocket Guard が Off なら、ずっと。
    // ポケットの中（近い）のときはつけない（眠らせるのは PocketSensor）。そのあとは端末の設定の時間で消える
    private var lastTouchAt = 0L
    private val keptOn = KeepOnFlag()
    private val screenTick = object : Runnable {
        override fun run() {
            val playing = controller?.isPlaying == true
            val on = Guard.keepScreenOn(
                android.os.SystemClock.elapsedRealtime() - lastTouchAt, playing, Guard.pocket.value,
                Guard.near.value, visualizer = Visualizer.showing.value,
                clock = LandscapeMode.showing.value, busy = Guard.busy)
            if (keptOn.change(on)) {
                val flag = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                if (on) window.addFlags(flag) else window.clearFlags(flag)
            }
            keyHandler.postDelayed(this, SCREEN_TICK_MS)
        }
    }

    private fun touched() {
        lastTouchAt = android.os.SystemClock.elapsedRealtime()
        if (keptOn.isOff) { keyHandler.removeCallbacks(screenTick); screenTick.run() }
    }

    /** 画面に触ったら、スリープタイマーなどの「操作した」に数える（Sockhop と同じ） */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        val action = ev.actionMasked
        // ポケットの中（近接センサーが近い）で始まった触り方は、離すまで全部捨てる。
        // 触っている途中で近くなったら、そこで取り消す
        if (action == android.view.MotionEvent.ACTION_DOWN) swallowing = Guard.near.value
        if (!swallowing && Guard.near.value) {
            val cancel = android.view.MotionEvent.obtain(ev).apply { this.action = android.view.MotionEvent.ACTION_CANCEL }
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
            swallowing = true
        }
        if (swallowing) {
            if (action == android.view.MotionEvent.ACTION_UP || action == android.view.MotionEvent.ACTION_CANCEL) swallowing = false
            return true
        }
        if (action == android.view.MotionEvent.ACTION_DOWN) {
            PowerMgmt.userActivity()
            touched()
        }
        return super.dispatchTouchEvent(ev)
    }

    private var swallowing = false

    /** 管理役の PIN 画面を明示的インテントで開く。入っていなければ false */
    private fun openAdmin(): Boolean = runCatching {
        startActivity(Intent().setComponent(ComponentName(ADMIN_PACKAGE, ADMIN_PIN_ACTIVITY)))
    }.isSuccess
}

// ---------- 画面の積み重ね ----------

private sealed interface Page

/** 一覧の種類: フォルダ、お気に入り、よく聴く曲、プレイリストの入口、自分で作ったプレイリスト（[BrowsePage.playlist]） */
private enum class ListKind { Folder, Favorites, MostPlayed, Recent, Playlists, Playlist, Day }

private class BrowsePage(val listing: Listing, val isRoot: Boolean, val kind: ListKind = ListKind.Folder,
                         val playlist: Doc? = null, val files: Boolean = false,
                         /** ファイルが見つからない曲（プレイリストに書いてあるのにカードにない）の id */
                         val missing: Set<String> = emptySet()) : Page {
    var selected by mutableIntStateOf(0)
    /**
     * アルバムだけが並ぶ画面（アーティスト、アルバムのフォルダ）なら、ジャケットを2列で並べ、上に「再生」「シャッフル」。
     * Folders（[files]）の中は、実際のフォルダの並びをフォルダ名の一覧で出す（ジャケットで探すのは Albums・Artists）
     */
    val albums: Set<String> by lazy {
        if (kind != ListKind.Folder || isRoot || files) emptySet() else Catalog.albumIds(Catalog.rows(null), listing)
    }
    val grid: Boolean get() = Catalog.isAlbumGrid(listing, albums)
    /** 入口で「再生中」の行を出しているか（出し入れで選択がずれないように合わせる） */
    var showsQueue = false
    val listState = LazyListState()
}

private object NowPlayingPage : Page
/** 音のバーだけの画面（再生画面の小さなバーをタップで開く） */
private object SpectrumPage : Page
private object SetupPage : Page

/** 目覚ましの設定（Settings → Alarm） */
private class AlarmPage : Page {
    var selected by mutableIntStateOf(0)
}
/** 目覚ましの画面の行: On/Off・時・分・繰り返し・曲 */
private const val ALARM_ROWS = 5

private class SettingsPage : Page {
    var selected by mutableIntStateOf(0)
}
/** Settings の行の数（[SettingsScreen] の rows と同じ） */
private const val SETTINGS_COUNT = 15
private const val ALBUMS_ID = "wheel:albums"

/**
 * 曲を足すプレイリストを選ぶ画面（Masahiro が見せた音楽アプリの「プレイリストに追加」と同じ形）。
 * 行はジャケット（1曲目のアルバム）と名前、左に ○。いくつでも ○ を付けて、✓ でまとめて足す。× か MENU でやめる。
 * ホイールでは、プレイリストの下の2行が「＋ New Playlist…」と「✓ Add」
 */
private class PickPage(val title: String, val ids: List<String>, lists: List<Doc>, firsts: Map<String, String>,
                       full: Set<String>) : Page {
    var selected by mutableIntStateOf(0)
    var lists by mutableStateOf(lists); private set
    /** プレイリストの id → 1曲目の曲の id（絵に使う） */
    var firsts by mutableStateOf(firsts); private set
    /** もう全部の曲が入っているプレイリストの id（「Added」と出す） */
    var full by mutableStateOf(full); private set
    val checked = androidx.compose.runtime.mutableStateListOf<String>()
    val rows get() = lists.size + 2

    fun reload(lists: List<Doc>, firsts: Map<String, String>, full: Set<String>) {
        this.lists = lists; this.firsts = firsts; this.full = full
    }
}

/** 名前を入れる画面（新しいプレイリスト・プレイリストの名前の変更）。キーボードの ✓ か Save で [done] */
private class NamePage(val title: String, val initial: String, val done: (String) -> Unit) : Page

/** 曲情報の取得（Get Song Info）、曲名を手で変える（Rename a Song）、直前の1回を元に戻す（Undo Last Change） */
private class SongInfoPage(val flow: SongInfoFlow) : Page

/** アーティストの写真を選ぶ（長押しの「Choose Photo」） */
private class PhotoPage(val pick: PhotoPick) : Page

/** CD のジャケットを選ぶ（CD の画面の「Choose Cover」） */
private class CdCoverPage(val pick: CoverPick) : Page

/** CD の取り込み（USB の CD ドライブ） */
private class CdPage : Page {
    var selected by mutableIntStateOf(0)
    /** 「Stop Importing…」を押して、本当にやめるか聞いているところ（取り込みは押し間違えで止まらないように） */
    var askStop by mutableStateOf(false)
}

/** 日ごとの聴いた回数のカレンダー（Play History）。回すと1日ずつ動く */
private class HistoryPage : Page {
    var selected by mutableStateOf(java.time.LocalDate.now())
}

/**
 * 長押しのメニュー（Apple Music の長押しのように、その行でできること）。回して選び、真ん中で決める。MENU で閉じる
 */
private class ActionsPage(val title: String, val sub: String, val actions: List<Pair<String, () -> Unit>>,
                          /** 行の右に出す印（移す先を選ぶ画面のフォルダの「›」） */
                          val marks: List<String> = emptyList()) : Page {
    var selected by mutableIntStateOf(0)
}

/** テーマ選び。回すとその場で切り替わり、真ん中で決定、MENU で元に戻す */
private class ThemePage(val original: Int) : Page {
    var selected by mutableIntStateOf(original)
}

/** イコライザー選び。回すとその場で音が変わり、真ん中で決定、MENU で元に戻す */
private class EqPage(val original: Int) : Page {
    var selected by mutableIntStateOf(original)
}

private sealed interface Entry
/** メニューの項目（名前が決まっているもの） */
private sealed class MenuEntry(val label: String) : Entry
private object NowPlayingEntry : MenuEntry("Now Playing")
private object SettingsEntry : MenuEntry("Settings")
private object FavoritesEntry : MenuEntry("Favorites")
private object MostPlayedEntry : MenuEntry("Top 25 Most Played")
private object ArtistsEntry : MenuEntry("Artists")
private object AlbumsEntry : MenuEntry("Albums")
private object FoldersEntry : MenuEntry("Folders")
private object PlaylistsEntry : MenuEntry("Playlists")
private object SongsEntry : MenuEntry("Songs")
private object GenresEntry : MenuEntry("Genres")
private object RecentEntry : MenuEntry("Recently Added")
private object VisualizerEntry : MenuEntry("Visualizer")
private object HistoryEntry : MenuEntry("Play History")
private object CdEntry : MenuEntry("CD")
/** ジャケットの画面の上のボタン: 並んだアルバムを順に鳴らす・混ぜて鳴らす */
private object NewPlaylistEntry : MenuEntry("New Playlist…")
private object PlayAllEntry : MenuEntry("Play")
private object ShuffleAllEntry : MenuEntry("Shuffle")

/** 長押しのメニューがある行: 曲、プレイリスト、アルバム */
private fun holdable(e: Entry): Boolean = e is TrackEntry || e is PlaylistEntry || e is FolderEntry

/** メニューの行の名前（アルバムや曲は null） */
private fun menuLabel(e: Entry): String? = (e as? MenuEntry)?.label
private class FolderEntry(val doc: Doc) : Entry
private class TrackEntry(val index: Int, val doc: Doc) : Entry
/** 自分で作ったプレイリスト（Playlists の中の行） */
private class PlaylistEntry(val doc: Doc) : Entry

private fun entriesFor(page: BrowsePage, tiles: RootTiles = RootTiles()): List<Entry> = buildList {
    // トップはメニューだけ。並びは Apple Music のライブラリ（Playlists・Artists・Albums・Songs・Genres）に合わせ、
    // そのあとにカードのフォルダ（Folders）と設定
    if (page.isRoot) {
        // 再生中の曲はホイールの下の帯に出すので、Now Playing の行は置かない
        // Playlists にお気に入り・よく聴く25曲・最近入れた曲
        // CD ドライブがつながっている間は、一番上に「CD」
        if (Cd.state != CdState.None) add(CdEntry)
        add(PlaylistsEntry); add(ArtistsEntry); add(AlbumsEntry); add(FoldersEntry); add(HistoryEntry); add(VisualizerEntry); add(SettingsEntry)
        // 下に「Recently Played」と「Recently Added」のジャケット（RootScreen）
        tiles.played.forEach { add(FolderEntry(it)) }
        tiles.added.forEach { add(FolderEntry(it)) }
        return@buildList
    }
    // プレイリスト: お気に入り・よく聴く25曲・最近入れた曲、自分で作ったもの（listing.folders に入れてある）、新しく作る
    if (page.kind == ListKind.Playlists) {
        add(FavoritesEntry); add(MostPlayedEntry); add(RecentEntry)
        page.listing.folders.forEach { add(PlaylistEntry(it)) }
        add(NewPlaylistEntry)
        return@buildList
    }
    if (page.grid) {
        // ボタン、アルバム（ジャケット）、アルバムでないフォルダ（一番下に1行ずつ）の順
        add(PlayAllEntry); add(ShuffleAllEntry)
        page.listing.folders.filter { it.id in page.albums }.forEach { add(FolderEntry(it)) }
        page.listing.folders.filterNot { it.id in page.albums }.forEach { add(FolderEntry(it)) }
        return@buildList
    }
    page.listing.folders.forEach { add(FolderEntry(it)) }
    page.listing.tracks.forEachIndexed { i, d -> add(TrackEntry(i, d)) }
}

// ---------- 再生状態を Compose から読める形にする ----------

internal class PlayerState(private val c: MediaController, private val store: llm.slop.sockhop.SettingsStore? = null) : Player.Listener {
    /** 設定が変わったら（Shuffle を1曲の並びで切り替えたときは、再生の状態が変わらないので）読み直す */
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val storeListener: () -> Unit = { main.post { refresh() } }
    var isPlaying by mutableStateOf(false)
    var title by mutableStateOf("")
    var artist by mutableStateOf("")
    var album by mutableStateOf("")
    var currentId by mutableStateOf<String?>(null)
    var currentItem by mutableStateOf<androidx.media3.common.MediaItem?>(null)
    var index by mutableIntStateOf(0)
    var count by mutableIntStateOf(0)
    var position by mutableLongStateOf(0L)
    var duration by mutableLongStateOf(0L)
    var shuffle by mutableStateOf(false)
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_OFF)

    init {
        c.addListener(this)
        store?.addListener(storeListener)
        refresh()
    }

    override fun onEvents(player: Player, events: Player.Events) = refresh()

    fun refresh() {
        isPlaying = c.isPlaying
        val md = c.mediaMetadata
        title = md.title?.toString() ?: ""
        artist = md.artist?.toString() ?: ""
        album = md.albumTitle?.toString() ?: ""
        currentId = c.currentMediaItem?.mediaId
        currentItem = c.currentMediaItem
        index = c.currentMediaItemIndex
        count = c.mediaItemCount
        // Shuffle は設定の値を出す。1曲だけの並びでは Sockhop が並べ替えないので、再生の状態は Off のままになる
        shuffle = store?.let { it.int("shuffle") != 0 } ?: c.shuffleModeEnabled
        repeat = c.repeatMode
        tick()
    }

    fun tick() {
        position = c.currentPosition.coerceAtLeast(0)
        duration = c.duration.coerceAtLeast(0) // 不明なときは負の値が来る
    }

    /** 歌詞の行をタップしたとき、その時刻へ飛ぶ */
    fun seekTo(ms: Long) { c.seekTo(ms.coerceAtLeast(0)); tick() }

    /** 順番どおり ⇄ ランダム */
    fun toggleShuffle() { c.shuffleModeEnabled = !shuffle }

    /** 繰り返し: しない → 全部 → 1曲 → しない */
    fun nextRepeat() {
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    /** ◀◀・▶▶ の長押し: 押している間、少しずつ飛ぶ（2秒たつと大きく） */
    fun seekBy(dir: Int, heldMs: Long) {
        if (c.mediaItemCount == 0) return
        val step = if (heldMs < 2000) 3_000L else 10_000L
        val d = c.duration
        val to = (c.currentPosition + dir * step).coerceAtLeast(0)
        c.seekTo(if (d > 0) to.coerceAtMost(d - 1000).coerceAtLeast(0) else to)
        tick()
    }

    fun release() { c.removeListener(this); store?.removeListener(storeListener) }
}

// ---------- アプリ全体 ----------

@Composable
private fun WheelApp(
    controller: MediaController?,
    treeChangedAt: Long,
    cardRemovedAt: Long,
    pickRoot: () -> Boolean,
    openAdmin: () -> Boolean,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val theme = ThemeStore.current

    var tree by remember { mutableStateOf<Uri?>(null) }
    var loaded by remember { mutableStateOf(false) }
    val stack = remember { mutableStateListOf<Page>() }
    var signature by remember { mutableStateOf<String?>(null) }

    var notice by remember { mutableStateOf("") }
    // 曲情報を書き換えたあと、その画面を閉じたら一覧を読み直す（開いている間に読み直すと、入口に戻ってしまう）
    var rescanAt by remember { mutableLongStateOf(0L) }
    var pendingRescan by remember { mutableStateOf(false) }
    // 裏で続けている曲情報の取得（MENU で画面を離れたもの）。下の帯に進み具合を出し、タップで開く
    var background by remember { mutableStateOf<SongInfoFlow?>(null) }
    var noticeAt by remember { mutableLongStateOf(0L) }
    fun show(text: String) { notice = text; noticeAt = System.currentTimeMillis() }
    LaunchedEffect(noticeAt) {
        if (noticeAt == 0L) return@LaunchedEffect
        delay(4000)
        notice = ""
    }

    val state = remember(controller) { controller?.let { PlayerState(it, llm.slop.sockhop.SettingsStore.get(context)) } }
    DisposableEffect(state) { onDispose { state?.release() } }
    LaunchedEffect(state) {
        while (state != null) {
            state.tick()
            delay(500)
        }
    }

    // 抜かれたカードの曲を再生中なら、すぐに止める
    LaunchedEffect(cardRemovedAt, controller) {
        if (cardRemovedAt == 0L) return@LaunchedEffect
        controller?.run {
            val uri = currentMediaItem?.requestMetadata?.mediaUri ?: return@run
            val readable = runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
            }.getOrDefault(false)
            if (!readable) { stop(); clearMediaItems() }
        }
    }

    // CD を取り込んだら一覧を読み直す。CD が読めたら CD の画面を出し、ドライブが抜かれたら閉じる
    /**
     * 入口の画面の中身（カードの Music の一番上）を作り直す。Folders を開くときはここの並びを使うので、
     * 古いままだと、一番上に移した曲や取り込んだアルバムのフォルダが Folders に出ない
     */
    suspend fun refreshRoot(t: Uri) {
        val old = stack.firstOrNull() as? BrowsePage ?: return
        if (!old.isRoot) return
        val fresh = BrowsePage(WheelLibrary.root(context, t), isRoot = true)
        fresh.selected = old.selected
        stack[0] = fresh
    }

    // 読み直しても画面は入口に戻さない（取り込みの結果を CD の画面に出したままにする）。指紋を先に合わせておく
    LaunchedEffect(Cd.importedAt) {
        val t = tree
        if (Cd.importedAt == 0L || t == null) return@LaunchedEffect
        val idx = runCatching { WheelLibrary.scan(context, t) }.getOrNull() ?: return@LaunchedEffect
        if (idx.count == 0) return@LaunchedEffect // カードが抜かれて止まったとき（データベースを空にしない）
        signature = idx.signature
        refreshRoot(t)
        TagDb.scan(context, t, full = false)
    }
    val cdState = Cd.state
    LaunchedEffect(cdState::class) {
        val top = stack.lastOrNull()
        when {
            cdState is CdState.Ready && top !is CdPage -> stack.add(CdPage())
            cdState == CdState.None -> stack.removeAll { it is CdPage || it is CdCoverPage }
        }
        (stack.lastOrNull() as? CdPage)?.selected = 0
    }

    // 起動時と、フォルダの選び直し・カードの抜き差しのたびに読み直す。
    // 中身が変わっていたら一覧を作り直し、「曲を更新した（N曲）」を出す。
    LaunchedEffect(treeChangedAt, rescanAt) {
        delay(if (loaded) 1500 else 0) // カードの付け外しが落ち着くのを待つ（その間に次の変化が来たらやり直し）
        val t = WheelLibrary.tree(context)
        if (t == null) {
            tree = null
            stack.clear()
            stack.add(SetupPage)
            signature = null
            loaded = true
            Intro.ready.value = true
            return@LaunchedEffect
        }
        // 起動したときは、前に保存した木ですぐに一覧を出す（読み直しは下で裏で行い、違えば差し替える）
        if (!loaded) WheelLibrary.load(context, t)?.let { saved ->
            tree = t
            signature = saved.signature
            stack.clear()
            stack.add(BrowsePage(WheelLibrary.root(context, t), isRoot = true))
            loaded = true
            Intro.ready.value = true
            android.util.Log.i("WheelLibrary", "showed saved list: ${saved.count} songs")
        }
        // 曲情報の書き換えが途中で止まっていたら（電源断など）、読み直す前に元に戻す
        if (runCatching { llm.slop.sockhop.wheel.tag.SafeRewrite(context, t).recover() }.getOrDefault(false)) {
            EventLog.log("songinfo", "recovered an unfinished rewrite")
        }
        // 木を丸ごと読んでメモリに持つ（WheelLibrary.index）。一覧はここから出す
        val started = android.os.SystemClock.uptimeMillis()
        val idx = runCatching { WheelLibrary.scan(context, t) }.getOrNull()
        android.util.Log.i("WheelLibrary", "scanned ${idx?.count} songs in ${idx?.dirs?.size} folders, md5 ${idx?.signature}, ${android.os.SystemClock.uptimeMillis() - started} ms")
        val sig = idx?.signature ?: ""
        val count = idx?.count ?: 0
        // お気に入りと聴いた回数は Sockhop のデータベースに入る。まだ作られていなければ作る（裏で）
        if (count > 0 && TagDb.loaded && TagDb.tracks.isEmpty() && TagDb.progress == null) TagDb.scan(context, t, full = true)
        val first = !loaded || tree != t || signature == null
        if (!first && sig == signature) return@LaunchedEffect
        val root = WheelLibrary.root(context, t)
        val wasLoaded = loaded && signature != null
        tree = t
        signature = sig
        stack.clear()
        stack.add(BrowsePage(root, isRoot = true))
        loaded = true
        Intro.ready.value = true
        when {
            // カードが抜かれた・読めないときはデータベースに触らない（再生回数や評価を消さないため）
            count == 0 -> if (wasLoaded) show("No songs on the microSD card")
            wasLoaded -> {
                TagDb.scan(context, t, full = false) // Sockhop のデータベースも更新する（統計は残る）
                show("Library updated ($count ${if (count == 1) "song" else "songs"})")
            }
        }
    }

    var volumeShownAt by remember { mutableLongStateOf(0L) }
    var fastAt by remember { mutableLongStateOf(0L) } // 一覧を速く回した時刻（頭文字を出す）
    val page = stack.lastOrNull()
    val hasQueue = (state?.count ?: 0) > 0
    // 入口の「再生中」の行が増えたり消えたりしても、同じ行を選んだままにする
    stack.forEach { p ->
        if (p is BrowsePage && p.isRoot && p.showsQueue != hasQueue) {
            p.selected = (p.selected + if (hasQueue) 1 else -1).coerceAtLeast(0)
            p.showsQueue = hasQueue
        }
    }
    // トップのジャケット（最近聴いたアルバム・最近入ったアルバム）と、下の帯に出す「最後に聴いた曲」
    val libRows = remember(TagDb.tracks, TagDb.statsRevision, signature, tree) {
        val t = tree
        if (t == null) emptyList() else Catalog.rows(WheelLibrary.index?.takeIf { it.tree == t }?.dirs?.values?.flatten()?.map { it.id }?.toSet())
    }
    val rootTiles = remember(libRows) {
        RootTiles(Catalog.recentlyPlayedAlbums(libRows, RECENT_TILES), Catalog.recentAlbums(libRows, RECENT_TILES))
    }
    val lastPlayed = remember(libRows) { Catalog.lastPlayed(libRows) }
    // 再生の並びの今の曲がカードから消えていたら（曲を消した・カードを入れ替えた）、止まっている間に
    // カードにある最後に聴いた曲の並びへ差し替える（鳴らさない）。そのままだと ▶ やイヤホンのボタンで何も鳴らない
    LaunchedEffect(state?.currentId, lastPlayed, tree) {
        val c = controller ?: return@LaunchedEffect
        val t = tree ?: return@LaunchedEffect
        val id = state?.currentId ?: return@LaunchedEffect
        val last = lastPlayed ?: return@LaunchedEffect
        // まず消えたかを確かめずに見る（確かめるのはカードを読むので重い）
        if (!Catalog.replaceStaleQueue(c.isPlaying, id, last.id, gone = true)) return@LaunchedEffect
        val gone = withContext(Dispatchers.IO) { !docExists(context, llm.slop.sockhop.ui.MusicTree.docUri(t, id)) }
        // 確かめている間に鳴らし始めた・曲が変わったなら触らない
        if (c.currentMediaItem?.mediaId != id || !Catalog.replaceStaleQueue(c.isPlaying, id, last.id, gone)) return@LaunchedEffect
        val l = runCatching { WheelLibrary.list(context, t, Doc(last.dirId, last.dirName, isDir = true)) }.getOrNull()
            ?: return@LaunchedEffect
        val i = l.tracks.indexOfFirst { it.id == last.id }
        if (i >= 0 && !c.isPlaying) {
            EventLog.log("queue", "song gone ($id); switched to last played ${last.label}")
            c.setMediaItems(l.items(t), i, 0); c.prepare()
        }
    }
    val rowById = remember(libRows) { libRows.associateBy { it.id } }
    // 全部のアルバムの小さい絵を裏で作って覚える（一覧を回したとき、絵が待たずに出るように）。起動の邪魔をしないよう少し待つ
    LaunchedEffect(libRows) {
        if (libRows.isEmpty()) return@LaunchedEffect
        delay(WARM_AFTER_MS)
        ArtStore.warmThumbs(context, libRows)
    }
    // 次と前の曲のジャケット・色・歌詞を先に読み、次の曲のファイルも一度読んでおく（曲が変わったその場で出す・鳴らす）
    LaunchedEffect(state?.currentId, state?.shuffle) {
        val c = controller ?: return@LaunchedEffect
        if (state?.currentId == null) return@LaunchedEffect
        delay(PREFETCH_AFTER_MS) // 今の曲の分を先に
        val around = listOf(c.nextMediaItemIndex, c.previousMediaItemIndex).filter { it in 0 until c.mediaItemCount }
            .map { c.getMediaItemAt(it) }
        for (item in around) {
            ArtStore.full(context, item)
            item.requestMetadata.mediaUri?.let { ArtStore.lyrics(context, it) }
        }
        around.firstOrNull()?.requestMetadata?.mediaUri?.let { ArtStore.warmFile(context, it) }
    }
    val entries = (page as? BrowsePage)?.let { entriesFor(it, rootTiles) }.orEmpty()

    val feedback = remember { Feedback(context) }
    DisposableEffect(Unit) { onDispose { feedback.release() } }

    /** 今のカードにある曲の id（ほかのカードの曲の記録は残るが、一覧には出さない）。分からなければ null */
    fun present(t: android.net.Uri): Set<String>? =
        WheelLibrary.index?.takeIf { it.tree == t }?.dirs?.values?.flatten()?.map { it.id }?.toSet()

    /** ハートの記録（曲ごと） */
    val songHearts = remember { TagDbHearts(context) }

    /** 今のカードの曲から、行のハートを作る。前の版のアルバム・フォルダのハートが残っていれば、先に曲へ移す */
    fun hearts(): HeartBook {
        FavoriteAlbums.migrate(context, Catalog.rows(null), songHearts)
        return HeartBook(Catalog.rows(tree?.let(::present)), songHearts)
    }

    /** 目覚ましで鳴らす曲: 選んだ曲（カードにあるものだけ、その順）。なければお気に入りを混ぜて、それもなければ全部の曲を混ぜて */
    fun alarmSongs(t: Uri): List<Uri> {
        val rows = Catalog.rows(present(t))
        val listed = rows.mapTo(HashSet()) { it.id }
        // 名前を変えた直後は、まだ一覧に新しい名前がないことがあるので、カードも見る
        val chosen = Alarm.songIds.value.takeIf { Alarm.useChosen.value }.orEmpty()
            .filter { it in listed || WheelLibrary.onCard(context, t, it) }
        val list = chosen.ifEmpty { rows.filter { Favorites.isFavorite(it.id) }.map { it.id }.shuffled() }
            .ifEmpty { rows.map { it.id }.shuffled().take(ALARM_FALLBACK_SONGS) }
        return list.map { MusicTree.docUri(t, it) }
    }

    /** Playlists の画面（自分で作ったプレイリストはカードから読む） */
    suspend fun playlistsPage(t: Uri, selected: Int = 0) = BrowsePage(
        Listing(Doc("wheel:playlists", "Playlists", isDir = true), withContext(Dispatchers.IO) { Playlists.all(context, t) }, emptyList()),
        isRoot = false, kind = ListKind.Playlists).also { it.selected = selected }

    /** 自分で作ったプレイリストの曲の画面（ファイルの順。曲名はタグの曲名） */
    suspend fun playlistPage(t: Uri, doc: Doc, selected: Int = 0): BrowsePage {
        val docs = Playlists.paths(context, t, doc).map { Playlists.docsOf(t, it) }
        val rows = Catalog.rows(present(t)).associateBy { it.id }
        val tracks = docs.map { it.first }
        // カードにない曲（パソコンで名前を変えた・消した）は、薄くして「File not found」
        val missing = tracks.filter { WheelLibrary.exists(t, it.id) == false }.mapTo(HashSet()) { it.id }
        val l = Listing(Doc(doc.id, Playlists.nameOf(doc), isDir = true), emptyList(), tracks, docs.map { it.second },
            names = tracks.mapNotNull { d -> rows[d.id]?.let { d.id to it.label } }.toMap(),
            subs = tracks.mapNotNull { d -> rows[d.id]?.takeIf { it.byline != Catalog.UNKNOWN_ARTIST }?.let { d.id to it.byline } }.toMap() +
                missing.associateWith { Playlists.NOT_FOUND })
        return BrowsePage(l, isRoot = false, kind = ListKind.Playlist, playlist = doc, missing = missing).also { it.selected = selected }
    }

    /** 積んである Playlists とプレイリストの画面を、カードの中身で作り直す（作る・消す・名前を変える・曲を足すと呼ぶ） */
    suspend fun refreshPlaylists(t: Uri, renamed: Pair<Doc, Doc>? = null) {
        for (i in stack.indices) {
            val p = stack[i] as? BrowsePage
            val doc = p?.playlist?.let { if (it.id == renamed?.first?.id) renamed.second else it }
            when {
                p?.kind == ListKind.Playlists -> stack[i] = playlistsPage(t, p.selected)
                p != null && doc != null -> stack[i] = playlistPage(t, doc, p.selected)
            }
        }
    }

    /** 曲をいくつかのプレイリストに足して、知らせる */
    suspend fun addToPlaylists(t: Uri, docs: List<Doc>, ids: List<String>) {
        val paths = ids.map(Playlists::pathOf)
        val done = docs.map { d -> Playlists.nameOf(d) to Playlists.add(context, t, d, paths) }
        show(Playlists.addedMessage(done))
        EventLog.log("playlist", "added ${ids.size} songs to " + done.joinToString { "${it.first}=${it.second}" })
        refreshPlaylists(t)
    }

    /** 新しいプレイリストを作る（名前はキーボードで）。作れたら [after] */
    fun newPlaylist(t: Uri, after: suspend (Doc) -> Unit) {
        stack.add(NamePage("New Playlist", "") { name ->
            scope.launch {
                val doc = Playlists.create(context, t, name.trim())
                if (stack.lastOrNull() is NamePage) stack.removeAt(stack.lastIndex)
                if (doc == null) show("Couldn't make the playlist") else after(doc)
            }
        })
    }

    /** 足す先を選ぶ画面の中身: プレイリスト、それぞれの1曲目の id（絵に使う）、もう全部の曲が入っているもの */
    suspend fun pickLists(t: Uri, ids: List<String>): Triple<List<Doc>, Map<String, String>, Set<String>> {
        val lists = withContext(Dispatchers.IO) { Playlists.all(context, t) }
        val want = ids.map(Playlists::pathOf).toSet()
        val firsts = mutableMapOf<String, String>()
        val full = mutableSetOf<String>()
        for (d in lists) {
            val paths = Playlists.paths(context, t, d)
            paths.firstOrNull()?.let { firsts[d.id] = Playlists.docsOf(t, it).first.id }
            if (paths.containsAll(want)) full += d.id
        }
        return Triple(lists, firsts, full)
    }

    /** 長押しのメニューの「Add to Playlist…」: 足す先を選ぶ画面を開く（メニューと入れ替える） */
    fun pickPlaylist(t: Uri, title: String, ids: List<String>) = scope.launch {
        val (lists, firsts, full) = pickLists(t, ids)
        if (stack.lastOrNull() is ActionsPage) stack.removeAt(stack.lastIndex)
        stack.add(PickPage(title, ids, lists, firsts, full))
    }

    /** 足す先を選ぶ画面で「＋」: 新しいプレイリストを作って、選んだ印を付けた状態で戻る */
    fun pickNew(t: Uri, page: PickPage) = newPlaylist(t) { doc ->
        val (lists, firsts, full) = pickLists(t, page.ids)
        page.reload(lists, firsts, full)
        page.checked += doc.id
        page.selected = lists.indexOfFirst { it.id == doc.id }.coerceAtLeast(0)
    }

    /** 足す先を選ぶ画面で「✓」: 印を付けたプレイリストに足して閉じる。印がなければ知らせるだけ */
    fun pickDone(t: Uri, page: PickPage) {
        val docs = page.lists.filter { it.id in page.checked }
        if (docs.isEmpty()) { show("Choose a playlist first"); return }
        if (stack.lastOrNull() === page) stack.removeAt(stack.lastIndex)
        scope.launch { addToPlaylists(t, docs, page.ids) }
    }

    /** 足す先を選ぶ画面で真ん中（またはタップ）: プレイリストなら印を付け外し、下の2行は「＋」と「✓」 */
    fun pickSelect(t: Uri, page: PickPage) {
        val i = page.selected
        when {
            i < page.lists.size -> {
                val id = page.lists[i].id
                if (id in page.checked) page.checked -= id else page.checked += id
                feedback.tick()
            }
            i == page.lists.size -> pickNew(t, page)
            else -> pickDone(t, page)
        }
    }

    /** プレイリストの置き場（Sockhop の PlaylistFiles と同じ場所。設定で変えていればそこ） */
    fun playlistDirId(t: Uri): String = PlaylistFiles.customCatalog(context)?.let { PlaylistFiles.docIdOf(t, it.trimEnd('/')) }
        ?: (llm.slop.sockhop.ui.MusicTree.rootId(t).trimEnd('/') + "/" + PlaylistFiles.CATALOG_DIR)

    // ---------- Folders の「Move…」: 曲やフォルダを別のフォルダへ ----------

    /**
     * 動かしたあと: 木を読み直し、開いている Folders の画面を作り直す（入口に戻さない）。
     * なくなったフォルダの画面は閉じる。データベースも読み直す（聴いた回数とお気に入りは引き継がれる）
     */
    suspend fun refreshFolders(t: Uri) {
        val idx = WheelLibrary.scan(context, t)
        signature = idx.signature
        refreshRoot(t)
        val plDir = playlistDirId(t)
        // なくなったフォルダの画面から上は閉じる
        val gone = stack.indexOfFirst { it is BrowsePage && it.files && idx.dirs[it.listing.dir.id] == null }
        if (gone >= 0) while (stack.size > gone) stack.removeAt(stack.lastIndex)
        for (i in stack.indices) {
            val p = stack[i] as? BrowsePage
            if (p == null || !p.files) continue
            val l = WheelLibrary.list(context, t, p.listing.dir)
            val fresh = BrowsePage(Listing(p.listing.dir, WheelLibrary.withoutPlaylistDir(l.folders, plDir), l.tracks),
                isRoot = false, files = true)
            fresh.selected = p.selected.coerceIn(0, (fresh.listing.size - 1).coerceAtLeast(0))
            stack[i] = fresh
        }
        TagDb.scan(context, t, full = false)
    }

    /**
     * 長押しの「Get Lyrics」: フォルダ [dir] の曲（[only] があればその1曲）の歌詞を LRCLIB から取って横に置く。
     * 曲名・アーティスト・アルバム・長さはデータベースのタグから。置いたら木を読み直す（再生画面の歌詞に出るように）
     */
    fun getLyrics(t: Uri, dir: Doc, only: String?) {
        val songs = WheelLibrary.index?.dirs?.get(dir.id).orEmpty().filter { it.isTrack && (only == null || it.id == only) }
            .mapNotNull { d ->
                val row = Catalog.row(d.id) ?: return@mapNotNull null
                val sec = TagDb.track(d.id)?.lengthMs?.takeIf { it > 0 }?.let { (it / 1000).toInt() }
                d.name to llm.slop.sockhop.wheel.tagger.Track(row.disc, row.track, row.label,
                    row.byline.takeIf { it != Catalog.UNKNOWN_ARTIST }.orEmpty(), "", sec) to row.album.trim()
            }
        if (songs.isEmpty()) { show("No song info to look up"); return }
        scope.launch {
            show("Getting lyrics…")
            val album = songs.first().second
            val result = runCatching {
                llm.slop.sockhop.wheel.tag.LyricsFetch(context).run(dir.id, album,
                    songs.map { (p, _) -> llm.slop.sockhop.wheel.tag.LyricsFetch.Song(p.first, p.second) }) { k, n ->
                    if (n > 1 && k < n) show("Getting lyrics… ${k + 1} of $n")
                }
            }.getOrElse { show("Couldn't get lyrics"); return@launch }
            if (result.added > 0) refreshFolders(t)
            show(result.message())
        }
    }

    fun doMove(t: Uri, src: Doc, fromId: String, dir: Doc, merge: Boolean = false) {
        if (!merge && !Mover.canMove(src, fromId, dir.id)) { show("It's already in ${dir.name}"); return }
        scope.launch {
            show("Moving…")
            val out = Mover.move(context, t, src, fromId, dir.id, merge)
            while (stack.lastOrNull() is ActionsPage) stack.removeAt(stack.lastIndex)
            refreshFolders(t)
            show(out.message)
        }
    }

    /** 移す先を選ぶ画面の1段（[dir] の中のフォルダ）。一番上に「Move Here」と「New Folder…」 */
    suspend fun moveLevel(t: Uri, src: Doc, fromId: String, dir: Doc): ActionsPage {
        val l = WheelLibrary.list(context, t, dir)
        val folders = WheelLibrary.withoutPlaylistDir(l.folders, playlistDirId(t)).filterNot { it.id == src.id }
        val acts = mutableListOf<Pair<String, () -> Unit>>()
        acts += "Move Here" to { doMove(t, src, fromId, dir) }
        // フォルダは、中身だけをここへまとめることもできる（少し違う名前で2つできたアーティスト・アルバムを1つに）
        val merge = Mover.canMerge(src, dir.id) && dir.id != fromId
        if (merge) acts += "Merge Contents Here" to { doMove(t, src, fromId, dir, merge = true) }
        // 新しいフォルダを作って、その中を開く（「Move Here」で入れる）
        acts += "New Folder…" to {
            stack.add(NamePage("New Folder", "") { name ->
                scope.launch {
                    val made = Mover.mkdir(context, t, dir.id, name)
                    if (stack.lastOrNull() is NamePage) stack.removeAt(stack.lastIndex)
                    if (made == null) { show("Couldn't make the folder"); return@launch }
                    // 今の段を作り直して（新しいフォルダを出す）、新しいフォルダの段を開く
                    if (stack.lastOrNull() is ActionsPage) stack.removeAt(stack.lastIndex)
                    stack.add(moveLevel(t, src, fromId, dir))
                    stack.add(moveLevel(t, src, fromId, made))
                }
            })
        }
        folders.forEach { f -> acts += f.name to { scope.launch { stack.add(moveLevel(t, src, fromId, f)) }; Unit } }
        return ActionsPage(dir.name, "Move “${src.name.substringBeforeLast('.').ifEmpty { src.name }}” to…", acts,
            List(acts.size - folders.size) { "" } + folders.map { "›" })
    }


    /**
     * その日に聴いた曲目（多く聴いた順）。あとで名前を変えた・消した曲も、聴いたときの曲名で残し、
     * 薄くして「File not found」（鳴らせないだけ）
     */
    fun openDay(day: java.time.LocalDate) {
        val t = tree ?: return
        val played = PlayDiary.songsOn(day)
        if (played.isEmpty()) {
            show(if (PlayDiary.plays(day) > 0) "Songs weren't recorded on this day" else "No plays on this day")
            return
        }
        feedback.tick()
        val docs = played.map { Playlists.docsOf(t, it.path) }
        val tracks = docs.map { it.first }
        val missing = tracks.filter { WheelLibrary.exists(t, it.id) == false }.mapTo(HashSet()) { it.id }
        val l = Listing(Doc("wheel:day:$day", History.shortDay(day), isDir = true), emptyList(), tracks, docs.map { it.second },
            names = tracks.zip(played).associate { (d, s) -> d.id to s.title },
            subs = tracks.zip(played).associate { (d, s) ->
                d.id to listOf(if (d.id in missing) Playlists.NOT_FOUND else s.artist, History.timesShort(s.count))
                    .filter { it.isNotEmpty() }.joinToString("  ·  ")
            })
        stack.add(BrowsePage(l, isRoot = false, kind = ListKind.Day, missing = missing))
        EventLog.log("screen", "play history $day: ${played.size} songs")
    }

    fun open(entry: Entry) {
        val t = tree ?: return
        val p = page as? BrowsePage ?: return
        when (entry) {
            NowPlayingEntry -> stack.add(NowPlayingPage)
            SettingsEntry -> stack.add(SettingsPage())
            VisualizerEntry -> { Visualizer.showing.value = true; EventLog.log("screen", "visualizer") }
            CdEntry -> stack.add(CdPage())
            HistoryEntry -> { PlayDiary.load(context); stack.add(HistoryPage()); EventLog.log("screen", "play history") }
            PlayAllEntry, ShuffleAllEntry -> controller?.let { c ->
                // 並んだアルバムの曲を全部。シャッフルは混ぜる設定を入れて、どこかの曲から
                val rows = Catalog.gridTracks(Catalog.rows(present(t)), p.albums)
                if (rows.isEmpty()) return
                val mix = entry == ShuffleAllEntry
                c.shuffleModeEnabled = mix
                val items = Catalog.songListing(p.listing.dir, rows).items(t)
                Queue.play(c, items, if (mix) kotlin.random.Random.nextInt(items.size) else 0)
                EventLog.log("play", "${if (mix) "shuffle" else "all"} ${p.listing.dir.name}: ${items.size} songs")
                stack.add(NowPlayingPage)
            }
            FavoritesEntry, MostPlayedEntry -> {
                val tagRows = Catalog.rows(present(t))
                val book = if (entry == FavoritesEntry) hearts() else null
                val all = Favorites.rows(present(t))
                // お気に入りでは、上に ♥ のアルバム、下にそれ以外の ♥ の曲（アルバムの曲は、アルバムを開けばある）
                val inAlbums = book?.songsInLovedAlbums().orEmpty()
                val rows = if (book != null) Favorites.favorites(all).filter { it.id !in inAlbums } else Favorites.mostPlayed(all)
                val (docs, dirs) = Favorites.docs(rows)
                val dir = Doc(if (book != null) "wheel:favorites" else "wheel:most", menuLabel(entry)!!, isDir = true)
                val labels = tagRows.associate { it.id to it.label } // 曲名はタグの曲名
                val albums = book?.lovedAlbums(Catalog.albums(tagRows)).orEmpty()
                stack.add(BrowsePage(Listing(dir, albums, docs, dirs, names = labels,
                        subs = albums.associate { it.id to Catalog.artistOf(it.id) }), isRoot = false,
                    kind = if (book != null) ListKind.Favorites else ListKind.MostPlayed))
            }
            is FolderEntry -> scope.launch {
                // アーティスト・アルバムの仮のフォルダは、タグから一覧を作る
                val virtual = Catalog.isVirtual(entry.doc.id)
                val l = if (virtual) Catalog.listing(Catalog.rows(present(t)), entry.doc)
                    else WheelLibrary.list(context, t, entry.doc)
                // Folders の中から開いたフォルダは、そのままフォルダの並びで出す
                stack.add(BrowsePage(l, isRoot = false, files = !virtual && p.files))
            }
            // 入口のフォルダ一覧（カードの Music の中を、実際のフォルダの並びのまま。題は「Music」）
            FoldersEntry -> stack.add(BrowsePage(Listing(p.listing.dir.copy(name = "Music"),
                WheelLibrary.withoutPlaylistDir(p.listing.folders, playlistDirId(t)), p.listing.tracks), isRoot = false, files = true))
            ArtistsEntry -> stack.add(BrowsePage(Catalog.artistListing(Doc("wheel:artists", "Artists", isDir = true),
                Catalog.rows(present(t)), MusicTree.rootId(t)), isRoot = false))
            AlbumsEntry -> stack.add(BrowsePage(Catalog.albumListing(Doc(ALBUMS_ID, "Albums", isDir = true),
                Catalog.albums(Catalog.rows(present(t)))), isRoot = false))
            SongsEntry -> stack.add(BrowsePage(Catalog.songListing(Doc("wheel:songs", "Songs", isDir = true),
                Catalog.songs(Catalog.rows(present(t)))), isRoot = false))
            GenresEntry -> stack.add(BrowsePage(Listing(Doc("wheel:genres", "Genres", isDir = true),
                Catalog.genres(Catalog.rows(present(t))), emptyList()), isRoot = false))
            PlaylistsEntry -> scope.launch { stack.add(playlistsPage(t)) }
            NewPlaylistEntry -> newPlaylist(t) { doc -> show("Made ${Playlists.nameOf(doc)}"); refreshPlaylists(t) }
            is PlaylistEntry -> scope.launch { stack.add(playlistPage(t, entry.doc)) }
            RecentEntry -> stack.add(BrowsePage(Catalog.songListing(Doc("wheel:recent", "Recently Added", isDir = true),
                Catalog.recent(Catalog.rows(present(t)))), isRoot = false, kind = ListKind.Recent))
            is TrackEntry -> controller?.let { c ->
                val missing = p.missing
                if (entry.doc.id in missing) { show(Playlists.CANT_FIND); return@let }
                if (c.currentMediaItem?.mediaId == entry.doc.id) {
                    if (!c.isPlaying) c.play()
                } else {
                    // 見つからない曲は並びに入れない（入れると黙って飛ばされる）
                    val all = p.listing.items(t)
                    val (kept, at) = Playlists.skipMissing(all.size, { p.listing.tracks[it].id in missing }, entry.index)
                    // 曲をタップしたら、その曲から並びのとおりに（前に Shuffle を押していても混ぜない。Apple Music と同じ）
                    c.shuffleModeEnabled = false
                    Queue.play(c, kept.map { all[it] }, at)
                    if (kept.size < all.size) show(Playlists.skippedMessage(all.size - kept.size))
                }
                stack.add(NowPlayingPage)
            }
        }
    }

    fun step(selected: Int, delta: Int, size: Int): Int = (selected + delta).coerceIn(0, (size - 1).coerceAtLeast(0))

    /** 音量をホイールの1目盛り上げる・下げる（画面の 🔈・🔊 も同じ） */
    /** 歌詞とジャケットを切り替える（ホイールの真ん中・画面のジャケットや LYRICS をタップ） */
    fun toggleLyrics() {
        when (WheelLyrics.tap(WheelLyrics.showing.value, WheelLyrics.current.value != null)) {
            WheelLyrics.Tap.HIDE -> WheelLyrics.showing.value = false
            WheelLyrics.Tap.SHOW -> WheelLyrics.showing.value = true
            WheelLyrics.Tap.NONE -> show("No lyrics for this song")
        }
    }

    fun volumeStep(dir: Int) {
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
            if (dir > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
        volumeShownAt = System.currentTimeMillis()
        feedback.tick()
    }

    val onScroll: (Int, Int) -> Unit = { dir, accel ->
        when (page) {
            is BrowsePage -> {
                // 加速が効くのは一覧だけ。上限は一覧の長さで決める
                val n = accel.coerceAtMost(WheelAccel.cap(entries.size))
                val next = step(page.selected, dir * n, entries.size)
                if (next != page.selected) { page.selected = next; feedback.tick() }
                if (n > 1) fastAt = System.currentTimeMillis() // 頭文字を出す
            }
            NowPlayingPage, SpectrumPage -> volumeStep(dir)
            is AlarmPage -> {
                val next = step(page.selected, dir, ALARM_ROWS)
                if (next != page.selected) { page.selected = next; feedback.tick() }
            }
            is SettingsPage -> {
                val next = step(page.selected, dir, SETTINGS_COUNT)
                if (next != page.selected) { page.selected = next; feedback.tick() }
            }
            is ThemePage -> {
                val next = step(page.selected, dir, Themes.size)
                if (next != page.selected) {
                    page.selected = next
                    ThemeStore.index.intValue = next // その場で見た目を切り替える
                    feedback.tick()
                }
            }
            is EqPage -> {
                val next = step(page.selected, dir, EqPresets.size)
                if (next != page.selected) {
                    page.selected = next
                    EqState.select(context, next) // その場で音を変える
                    feedback.tick()
                }
            }
            is SongInfoPage -> if (page.flow.scroll(dir)) feedback.tick()
            is PhotoPage -> if (page.pick.scroll(dir)) feedback.tick()
            is CdCoverPage -> if (page.pick.scroll(dir)) feedback.tick()
            is CdPage -> {
                val next = step(page.selected, dir, cdActions(page, Cd.state, {}).size)
                if (next != page.selected) { page.selected = next; feedback.tick() }
            }
            is HistoryPage -> {
                // 1日ずつ（速く回すと1週間まで）。記録を始めた年の1月1日から今日まで
                val next = History.step(page.selected, dir * accel.coerceAtMost(History.MAX_STEP), History.start(), java.time.LocalDate.now())
                if (next != page.selected) { page.selected = next; feedback.tick() }
            }
            is ActionsPage -> {
                val next = step(page.selected, dir, page.actions.size)
                if (next != page.selected) { page.selected = next; feedback.tick() }
            }
            is PickPage -> {
                val next = step(page.selected, dir, page.rows)
                if (next != page.selected) { page.selected = next; feedback.tick() }
            }
            is NamePage, SetupPage, null -> Unit
        }
    }

    fun newSongInfoFlow(t: Uri, mode: SongInfoFlow.Mode, dir: Doc?, song: Doc?) = SongInfoFlow(
        context, t, scope,
        beforeWrite = { dirId ->
            // 書き換えるフォルダの曲を鳴らしていたら止める（名前が変わると、並びの曲が見つからなくなる）
            controller?.let { c ->
                val id = c.currentMediaItem?.mediaId
                if (dirId.isEmpty() || id?.startsWith("$dirId/") == true) { c.stop(); c.clearMediaItems() }
            }
        },
        changed = { pendingRescan = true },
        begin = SongInfoFlow.Begin(mode, dir, song),
    )

    /** 裏で曲情報を取っているときは、新しく始めずにその続きを開く */
    fun songInfoFlow(t: Uri, mode: SongInfoFlow.Mode, dir: Doc? = null, song: Doc? = null): SongInfoFlow {
        if (mode == SongInfoFlow.Mode.GET) background?.let { background = null; return it }
        return newSongInfoFlow(t, mode, dir, song)
    }

    /** 写真を選ぶ画面の真ん中: 「Keep Current」なら戻る、写真なら置いてから戻る */
    fun photoSelect(page: PhotoPage) {
        val p = page.pick
        if (p.state !is PhotoPick.Ready) return
        feedback.tick()
        if (p.keepSelected) { stack.remove(page); return }
        scope.launch {
            val msg = p.save(context)
            stack.remove(page)
            show(msg)
        }
    }

    /** CD のジャケットを選ぶ画面の真ん中: 選んだものを付けて（「No Cover」なら付けずに）CD の画面へ戻る */
    fun cdCoverSelect(page: CdCoverPage) {
        if (page.pick.covers == null) return
        feedback.tick()
        page.pick.chosen?.let { Cd.useCover(page.pick.album, it.jpeg) }
        stack.remove(page)
        (stack.lastOrNull() as? CdPage)?.selected = 0 // 「Choose Cover」の行が消えて「Eject」に当たらないように
    }

    /** CD の画面の行を押した */
    fun cdSelect(page: CdPage) {
        cdActions(page, Cd.state, close = { stack.removeAt(stack.lastIndex) }, chooseCover = { stack.add(CdCoverPage(CoverPick(it))) })
            .getOrNull(page.selected)?.second?.invoke()
    }

    /** 目覚ましの画面の真ん中・タップ */
    fun alarmSelect(row: Int) {
        when (row) {
            0 -> {
                Alarm.enabled.value = !Alarm.enabled.value
                if (Alarm.enabled.value) show("⏰ Alarm set for ${Alarm.timeLabel()}")
                else Alarm.snoozeUntil.longValue = 0L // 切ったら、スヌーズも鳴らさない
            }
            1 -> Alarm.hour.intValue = (Alarm.hour.intValue + 1) % HOURS
            2 -> Alarm.minute.intValue = (Alarm.minute.intValue / MINUTE_STEP * MINUTE_STEP + MINUTE_STEP) % MINUTES
            3 -> Alarm.repeat.value = Alarm.repeat.value.next()
            else -> if (Alarm.songIds.value.isEmpty()) show(ALARM_MUSIC_HINT)
                else Alarm.useChosen.value = !Alarm.useChosen.value
        }
        feedback.tick()
        Alarm.changed(context)
    }

    val onSelect: () -> Unit = {
        when (page) {
            SetupPage -> if (!pickRoot()) show("Parent: hold MENU 5 s → Choose Music Folder")
            is SongInfoPage -> { page.flow.select(); feedback.tick() }
            is PhotoPage -> photoSelect(page)
            is CdCoverPage -> cdCoverSelect(page)
            is CdPage -> cdSelect(page)
            // 真ん中: その日に聴いた曲目
            is HistoryPage -> openDay(page.selected)
            is ActionsPage -> page.actions.getOrNull(page.selected)?.second?.invoke()
            is PickPage -> tree?.let { pickSelect(it, page) }
            is BrowsePage -> entries.getOrNull(page.selected)?.let(::open)
            is AlarmPage -> alarmSelect(page.selected)
            is SettingsPage -> when (page.selected) {
                0 -> {
                    state?.toggleShuffle(); feedback.tick()
                    EventLog.log("setting", "shuffle toggled")
                }
                1 -> {
                    state?.nextRepeat(); feedback.tick()
                    EventLog.log("setting", "repeat changed")
                }
                2 -> stack.add(AlarmPage())
                3 -> {
                    SleepTimer.next(); feedback.tick()
                    if (SleepTimer.running) show("Music stops in ${SleepTimer.PRESETS[SleepTimer.preset.intValue]} min")
                }
                4 -> stack.add(ThemePage(ThemeStore.index.intValue))
                5 -> stack.add(EqPage(EqState.index.intValue))
                6 -> {
                    FeedbackSettings.sound.value = !FeedbackSettings.sound.value
                    FeedbackSettings.save(context)
                    feedback.tick()
                }
                7 -> {
                    FeedbackSettings.vibration.value = !FeedbackSettings.vibration.value
                    FeedbackSettings.save(context)
                    feedback.tick()
                }
                8 -> {
                    FeedbackSettings.wheel.value = !FeedbackSettings.wheel.value
                    FeedbackSettings.save(context)
                    feedback.tick()
                    EventLog.log("setting", "wheel=${FeedbackSettings.wheel.value}")
                }
                9 -> {
                    LandscapeMode.current.value = LandscapeMode.current.value.next()
                    LandscapeMode.save(context); feedback.tick()
                    EventLog.log("setting", "landscape=${LandscapeMode.current.value}")
                }
                10 -> {
                    Guard.autoLock.value = !Guard.autoLock.value; Guard.save(context); feedback.tick()
                    EventLog.log("setting", "autoLock=${Guard.autoLock.value}")
                }
                12, 13, 14 -> tree?.let { t ->
                    val mode = when (page.selected) {
                        12 -> SongInfoFlow.Mode.GET
                        13 -> SongInfoFlow.Mode.RENAME
                        else -> SongInfoFlow.Mode.UNDO
                    }
                    stack.add(SongInfoPage(songInfoFlow(t, mode)))
                }
                11 -> {
                    Guard.pocket.value = !Guard.pocket.value
                    Guard.save(context)
                    EventLog.log("setting", "pocket=${Guard.pocket.value}")
                    Guard.onPocketChanged?.invoke()
                    feedback.tick()
                }
            }
            is ThemePage -> {
                ThemeStore.save(context); stack.removeAt(stack.lastIndex)
                EventLog.log("setting", "theme ${Themes[ThemeStore.index.intValue].name}")
            }
            is EqPage -> {
                EqState.save(context); stack.removeAt(stack.lastIndex)
                EventLog.log("setting", "eq ${EqPresets[EqState.index.intValue].name}")
            }
            // 再生中の画面: 真ん中で歌詞とジャケットを切り替える
            NowPlayingPage -> toggleLyrics()
            else -> Unit
        }
    }

    /** 画面の行をタップ: その行に選択を移して（テーマと EQ はその場で切り替え）、真ん中を押したのと同じにする */
    val onTapRow: (Int) -> Unit = { i ->
        when (page) {
            is SettingsPage -> page.selected = i
            is AlarmPage -> page.selected = i
            is ActionsPage -> page.selected = i
            is CdPage -> page.selected = i
            is PickPage -> page.selected = i
            is ThemePage -> { page.selected = i; ThemeStore.index.intValue = i }
            is EqPage -> { page.selected = i; EqState.select(context, i) }
            else -> Unit
        }
        feedback.tap()
        onSelect()
    }

    /** ハートを付け外しする: 曲、またはアルバム（中の曲がまとめて変わる） */
    fun toggle(heart: Heart) {
        view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        show(when (heart.toggle()) {
            true -> "♥ Added to Favorites"
            false -> "Removed from Favorites"
            null -> if (heart is Heart.Song) "Can't add this song yet" else "Can't add this album yet"
        })
    }

    /** 曲のフォルダ（アルバム）。曲の id はフォルダの id + 「/名前」 */
    fun folderOf(id: String): Doc? {
        val dirId = id.substringBeforeLast('/', "").ifEmpty { return null }
        return Doc(dirId, dirId.substringAfterLast('/'), isDir = true)
    }

    /** 曲が直接入っているフォルダ。カタログのアルバム（Albums の行）なら、曲が1つのフォルダにまとまっているときだけ */
    fun albumFolder(doc: Doc): Doc? = when {
        doc.id.startsWith(Catalog.ALBUM) ->
            Catalog.tracks(Catalog.rows(null), doc.id).map { it.dirId }.distinct().singleOrNull()?.let { folderOf("$it/x") }
        Catalog.isVirtual(doc.id) || doc.id.startsWith("wheel:") -> null
        WheelLibrary.index?.dirs?.get(doc.id)?.any { it.isTrack } == true -> doc
        else -> null
    }

    /** 自分で作ったプレイリストの中の曲の長押し: 外す・1つ上へ・1つ下へ */
    fun inPlaylistActions(t: Uri, here: BrowsePage, i: Int, close: () -> Unit): List<Pair<String, () -> Unit>> {
        val pl = here.playlist ?: return emptyList()
        fun edit(change: (List<String>) -> List<String>, select: Int): () -> Unit = {
            close()
            scope.launch {
                val now = Playlists.read(context, t, pl) ?: run { show("Couldn't change the playlist"); return@launch }
                val next = change(now)
                if (next != now && !Playlists.save(context, t, pl, next)) show("Couldn't change the playlist")
                here.selected = select.coerceIn(0, (next.size - 1).coerceAtLeast(0))
                refreshPlaylists(t)
            }
        }
        return buildList {
            add("Remove from Playlist" to edit({ Playlists.removed(it, i) }, i))
            if (i > 0) add("Move Up" to edit({ Playlists.moved(it, i, -1) }, i - 1))
            if (i < here.listing.tracks.size - 1) add("Move Down" to edit({ Playlists.moved(it, i, 1) }, i + 1))
        }
    }

    /** プレイリストの行の長押し: 名前を変える・消す（消すのは確かめてから） */
    fun playlistActions(t: Uri, doc: Doc, replaceWith: (Page) -> Unit, close: () -> Unit): List<Pair<String, () -> Unit>> {
        val name = Playlists.nameOf(doc)
        val rename: () -> Unit = {
            replaceWith(NamePage("Rename Playlist", name) { newName ->
                scope.launch {
                    val renamed = Playlists.rename(context, t, doc, newName.trim())
                    if (stack.lastOrNull() is NamePage) stack.removeAt(stack.lastIndex)
                    if (renamed == null) show("Couldn't rename the playlist") else refreshPlaylists(t, doc to renamed)
                }
            })
        }
        val delete: () -> Unit = {
            close()
            scope.launch {
                show(if (Playlists.delete(context, t, doc)) "Deleted $name" else "Couldn't delete the playlist")
                refreshPlaylists(t)
            }
        }
        // 上を「Cancel」にして、うっかり真ん中を押しても消えないように
        val confirm: () -> Unit = {
            replaceWith(ActionsPage("Delete $name?", "The songs stay on the card", listOf("Cancel" to close, "Delete" to delete)))
        }
        return listOf("Rename Playlist" to rename, "Delete Playlist" to confirm)
    }

    /** 長押しのメニューを開く: 曲、アルバム、フォルダ。できることがなければ開かない */
    /** Folders の中の行なら、今いるフォルダの id と、Folders の一番上のフォルダ（移す先を選ぶ画面の始まり） */
    fun movable(e: Entry): Pair<String, Doc>? {
        val p = page as? BrowsePage ?: return null
        if (!p.files || (e !is TrackEntry && e !is FolderEntry)) return null
        val top = stack.firstOrNull { it is BrowsePage && it.files } as? BrowsePage ?: return null
        return p.listing.dir.id to top.listing.dir
    }

    /** 長押しのメニューの「Move…」: 移す先を選ぶ画面（Folders の一番上から）をメニューと入れ替える */
    fun openMove(t: Uri, src: Doc, fromId: String, root: Doc) {
        scope.launch {
            val first = moveLevel(t, src, fromId, root)
            if (stack.lastOrNull() is ActionsPage) stack.removeAt(stack.lastIndex)
            stack.add(first)
        }
    }

    /** 長押しのメニューの「Use for Alarm」: この曲（アルバム・プレイリスト）で起こす */
    fun useForAlarm(title: String, ids: List<String>) {
        if (ids.isEmpty()) { show(Playlists.CANT_FIND); return }
        Alarm.choose(context, title, ids)
        show("⏰ Alarm music: $title" + if (Alarm.enabled.value) "" else "\nTurn the alarm on in Settings → Alarm")
    }

    fun openActions(e: Entry) {
        val t = tree ?: return
        val acts = mutableListOf<Pair<String, () -> Unit>>()
        fun replaceWith(p: Page) { stack.removeAt(stack.lastIndex); stack.add(p) }
        fun close() { if (stack.lastOrNull() is ActionsPage) stack.removeAt(stack.lastIndex) }
        val title: String
        val sub: String
        // その日の曲目の、見つからない曲には何もしない（記録として見せるだけ）
        if (e is TrackEntry && (page as? BrowsePage)?.let { it.kind == ListKind.Day && e.doc.id in it.missing } == true) return
        when {
            e is TrackEntry -> {
                val row = Catalog.rows(null).firstOrNull { it.id == e.doc.id }
                title = row?.label ?: e.doc.name.substringBeforeLast('.')
                // アーティストと聴いた回数
                sub = listOfNotNull(row?.who?.takeIf { it.isNotEmpty() }, PlayDiary.timesLabel(Favorites.plays(e.doc.id))).joinToString("  ·  ")
                val fav = Favorites.isFavorite(e.doc.id)
                acts += (if (fav) "Remove from Favorites" else "Add to Favorites") to { close(); toggle(Heart.Song(e.doc.id, songHearts)) }
                acts += "Add to Playlist…" to { pickPlaylist(t, title, listOf(e.doc.id)); Unit }
                acts += "Use for Alarm" to { close(); useForAlarm(title, listOf(e.doc.id)) }
                // 自分で作ったプレイリストの中なら、外す・動かす
                val inList = (page as? BrowsePage)?.takeIf { it.kind == ListKind.Playlist && e.index >= 0 }
                if (inList != null) acts += inPlaylistActions(t, inList, e.index, ::close)
                movable(e)?.let { (from, root) -> acts += "Move…" to { openMove(t, e.doc, from, root) } }
                folderOf(e.doc.id)?.let { d ->
                    acts += "Rename" to { replaceWith(SongInfoPage(songInfoFlow(t, SongInfoFlow.Mode.RENAME, d, e.doc))) }
                    acts += "Get Song Info & Artwork" to { replaceWith(SongInfoPage(songInfoFlow(t, SongInfoFlow.Mode.GET, d))) }
                    acts += "Get Lyrics" to { close(); getLyrics(t, d, e.doc.id) }
                }
            }
            e is FolderEntry && e.doc.id.startsWith(Catalog.ARTIST) -> {
                // アーティスト: 一覧の丸い絵にする写真を選ぶ（写真を置くフォルダがあるときだけ）
                title = e.doc.name
                sub = ""
                val who = e.doc.id.removePrefix(Catalog.ARTIST)
                val dirs = Catalog.artistPhotoDirs(Catalog.rows(present(t)), MusicTree.rootId(t))[who].orEmpty()
                if (dirs.isNotEmpty()) acts += "Choose Photo" to { replaceWith(PhotoPage(PhotoPick(who, dirs))) }
            }
            e is FolderEntry -> {
                title = e.doc.name
                sub = ""
                if (!e.doc.id.startsWith(Catalog.ARTIST)) {
                    // ハートはアルバムだけ（フォルダには付けない。曲はアルバムを開いて付ける）
                    hearts().of(e.doc)?.let { h ->
                        acts += (if (h.isOn) "Remove from Favorites" else "Add to Favorites") to { close(); toggle(h) }
                    }
                    val ids = Catalog.tileTracks(Catalog.rows(present(t)), e.doc.id).map { it.id }
                    if (ids.isNotEmpty()) acts += "Add to Playlist…" to { pickPlaylist(t, title, ids); Unit }
                    if (ids.isNotEmpty()) acts += "Use for Alarm" to { close(); useForAlarm(title, ids) }
                }
                movable(e)?.let { (from, root) -> acts += "Move…" to { openMove(t, e.doc, from, root) } }
                albumFolder(e.doc)?.let { d ->
                    acts += "Get Song Info & Artwork" to { replaceWith(SongInfoPage(songInfoFlow(t, SongInfoFlow.Mode.GET, d))) }
                    acts += "Get Lyrics" to { close(); getLyrics(t, d, null) }
                    acts += "Rename Songs" to { replaceWith(SongInfoPage(songInfoFlow(t, SongInfoFlow.Mode.RENAME, d))) }
                }
            }
            e is PlaylistEntry -> {
                title = Playlists.nameOf(e.doc)
                sub = ""
                acts += playlistActions(t, e.doc, ::replaceWith, ::close)
                acts += "Use for Alarm" to {
                    close()
                    scope.launch { useForAlarm(title, playlistPage(t, e.doc).listing.tracks.map { it.id }) }
                    Unit
                }
            }
            else -> return
        }
        if (acts.isEmpty()) return
        view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        stack.add(ActionsPage(title, sub, acts))
    }

    /** 真ん中の長押し: 一覧で選んでいる行、または再生中の曲のメニュー */
    val onSelectHold: () -> Unit = {
        when (page) {
            NowPlayingPage -> state?.currentId?.let { id ->
                openActions(TrackEntry(-1, Doc(id, id.substringAfterLast('/'), isDir = false)))
            }
            is BrowsePage -> entries.getOrNull(page.selected)?.let(::openActions)
            else -> Unit
        }
    }

    /** 下の帯をタップ: 鳴らす曲があれば再生中の画面へ。なければ最後に聴いた曲を、そのフォルダの並びで鳴らす */
    fun openMini(last: Catalog.Row?, fromQueue: Boolean) {
        val c = controller ?: return
        if (fromQueue) { stack.add(NowPlayingPage); return }
        val t = tree ?: return
        val row = last ?: return
        scope.launch {
            val l = WheelLibrary.list(context, t, Doc(row.dirId, row.dirName, isDir = true))
            val i = l.tracks.indexOfFirst { it.id == row.id }
            if (i >= 0) { Queue.play(c, l.items(t), i); stack.add(NowPlayingPage) }
        }
    }

    fun onTapSongInfo(p: SongInfoPage, i: Int) { p.flow.tap(i); onSelect() }

    val onMenu: () -> Unit = menu@{
        val top0 = stack.lastOrNull()
        if (top0 is SongInfoPage && top0.flow.canRunInBackground) {
            background = top0.flow
            stack.removeAt(stack.lastIndex)
            EventLog.log("songinfo", "continues in the background")
            show("Still getting song info.\nTap the bar below to see it.")
            return@menu
        }
        if (top0 is SongInfoPage && top0.flow.menu()) return@menu
        if (top0 is SongInfoPage && pendingRescan) { pendingRescan = false; rescanAt = System.currentTimeMillis() }
        when (val top = stack.lastOrNull()) {
            is ThemePage -> ThemeStore.index.intValue = top.original // 決定せずに戻ったら元のテーマ
            is EqPage -> EqState.select(context, top.original)
            else -> Unit
        }
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    val onPlayPause: () -> Unit = {
        controller?.run {
            when {
                mediaItemCount == 0 -> Unit
                isPlaying -> pause()
                playbackState == Player.STATE_ENDED -> { seekTo(0, 0L); play() }
                else -> play()
            }
        }
    }

    // 裏の曲情報の取得が終わったら（候補選び・変更の一覧・お知らせの画面になったら）、ブルブルと知らせる
    val backgroundBusy = background?.canRunInBackground
    LaunchedEffect(background, backgroundBusy) {
        if (background != null && backgroundBusy == false) {
            Guard.buzz(context, locked = false)
            EventLog.log("songinfo", "background finished")
            // 横の画面には帯がない
            show(if (LandscapeMode.showing.value) "Song info is ready." else "Song info is ready.\nTap the bar below.")
        }
    }

    // 入口で戻るを押しても、ロックダウン中はプレーヤーを閉じない（閉じると管理役の HOME が数えてしまう）
    BackHandler {
        when {
            stack.size > 1 -> onMenu()
            !inLockTask(context) -> (context as? android.app.Activity)?.moveTaskToBack(true)
        }
    }

    // 再生画面は枠を外して全画面（ジャケットを端から端まで、背景はジャケットの色）
    val full = (page == NowPlayingPage || page == SpectrumPage) && state != null
    // 本体の色が暗いテーマでは、上端の時計や電池のアイコンを白くする（全画面の再生画面は暗いので白）
    val bodyIsLight = theme.body.luminance() > 0.5f && !full &&
        LocalConfiguration.current.orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE
    LaunchedEffect(bodyIsLight) {
        val window = (context as? android.app.Activity)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).run {
            isAppearanceLightStatusBars = bodyIsLight
            isAppearanceLightNavigationBars = bodyIsLight
        }
    }

    // 目覚ましが鳴ったら: 選んだ曲（なければお気に入りを混ぜて）を、本体のスピーカーから小さな音で鳴らす
    AlarmRinger(controller, ready = tree != null) { tree?.let(::alarmSongs).orEmpty() }

    // 横にしたとき（Settings → Landscape が Off でなければ、向きは本体の傾きに合わせる。落ち着いてから回す: Tilt）
    val mode = LandscapeMode.current.value
    DisposableEffect(mode) {
        val activity = context as? android.app.Activity
        val watcher = if (mode != LandscapeMode.Off && activity != null) TiltWatcher(activity) else null
        if (watcher == null || !watcher.canDetectOrientation()) {
            activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        watcher?.enable()
        onDispose { watcher?.stop() }
    }
    val landscape = mode != LandscapeMode.Off &&
        LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    SideEffect { LandscapeMode.showing.value = landscape }
    if (landscape) {
        Box(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(NowPlayingBackdrop.top.value, NowPlayingBackdrop.bottom.value)))
                .safeDrawingPadding()
        ) {
            LandscapeScreen(state, mode)
            if (Guard.locked.value) LockShade(true) { show(LOCKED_NOTICE) }
            if (notice.isNotEmpty()) Text(notice, color = Color.White, fontSize = 15.sp,
                modifier = Modifier.align(Alignment.BottomCenter).background(theme.bezel.copy(alpha = 0.85f)).padding(12.dp))
        }
        return
    }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .then(if (full) Modifier.background(Brush.verticalGradient(listOf(NowPlayingBackdrop.top.value, NowPlayingBackdrop.bottom.value)))
                  else Modifier.background(theme.body))
            // ロックダウン中は下のバーを隠しているので、その分の余白を取らない。
            // 取ると、電源ボタンで画面を戻したときにバーが一瞬出て、画面が縮んで広がる（実機で確認）。
            // 一瞬出たバーは、ホイールの下端に重なるだけ
            .then(if (LockTaskState.locked.value) Modifier.windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                  else Modifier.safeDrawingPadding())
            // 下の操作（ボタン・ホイール）がどの画面でも同じ場所に来るように、下の余白は全画面でも同じ
            .padding(start = if (full) 0.dp else 20.dp, end = if (full) 0.dp else 20.dp,
                top = if (full) 0.dp else 24.dp, bottom = 24.dp)
    ) {
        // ホイールの直径: 画面幅の78%。正方形に近い画面では高さの40%で抑える
        // ホイールの下に再生中の帯（約64dp）を置くので、高さの36%まで
        val wheelSize = min(maxWidth * 0.78f, maxHeight * 0.36f)
        // ホイールを出すか（Settings → Click Wheel）。曲のフォルダがまだないときは、親が MENU の長押しを使えるよう出す
        val showWheel = FeedbackSettings.wheel.value || page == SetupPage
        // なぞりの見張りは最初に作ったままなので、戻る処理はいつも今のものを呼ぶ
        val swipeBack by rememberUpdatedState { feedback.tap(); onMenu() }
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        // 戻るときに指について動く量（px）。0 ならふつう
        val swipeX = remember { Animatable(0f) }
        val swipeScope = rememberCoroutineScope()
        // 下の再生中の帯の高さ（px）。全画面ではこの分を空ける。まだ測っていなければ 64dp
        val miniDefault = with(LocalDensity.current) { MINI_DEFAULT_DP.dp.roundToPx() }
        var miniH by remember { mutableIntStateOf(miniDefault) }
        var swipeW by remember { mutableFloatStateOf(1f) }
        val swipeDensity = LocalDensity.current.density
        val endSwipe by rememberUpdatedState { velocity: Float ->
            swipeScope.launch {
                if (EdgeSwipe.commits(swipeX.value, swipeW, velocity, swipeDensity)) {
                    swipeX.animateTo(swipeW, tween(SWIPE_OUT_MS))
                    swipeBack()
                } else {
                    swipeX.animateTo(0f, tween(SWIPE_BACK_MS))
                }
                swipeX.snapTo(0f)
            }
        }
        // 画面1枚分の中身。戻る途中は、1つ上の画面も下に描く
        @Composable
        fun PageBody(p: Page) {
            val es = if (p === page) entries else (p as? BrowsePage)?.let { entriesFor(it, rootTiles) }.orEmpty()
            when {
                !loaded -> Message("Loading…")
                p == SetupPage -> Message(
                    "No music folder yet\n\nParent: hold MENU for 5 s,\nthen Choose Music Folder\n(the Music folder on the microSD card)")
                p is BrowsePage -> BrowseScreen(p, es, state, fastAt, rootTiles,
                    onHold = { e -> p.selected = es.indexOf(e); openActions(e) },
                    hearts = remember(p) { hearts() }, onHeart = { h -> feedback.tap(); toggle(h) }) { feedback.tap(); open(it) }
                p == NowPlayingPage && state != null -> NowPlayingScreen(
                    state, audio, volumeShownAt, onHeart = { state.currentId?.let { toggle(Heart.Song(it, songHearts)) } },
                    onLyrics = { feedback.tap(); toggleLyrics() },
                    onVolume = VolumeInput(step = { dir -> if (dir != 0) volumeStep(dir) }) { v ->
                        if (v != audio.getStreamVolume(AudioManager.STREAM_MUSIC)) {
                            audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                            feedback.tick()
                        }
                        volumeShownAt = System.currentTimeMillis()
                    },
                    full = true,
                    onSpectrum = { feedback.tap(); stack.add(SpectrumPage) },
                )
                p == SpectrumPage && state != null -> SpectrumScreen(state) { feedback.tap(); onMenu() }
                p == NowPlayingPage || p == SpectrumPage -> Message("Connecting…")
                p is SettingsPage -> SettingsScreen(p, state, onTapRow)
                p is AlarmPage -> AlarmScreen(p, onTapRow) { feedback.tick() }
                p is ActionsPage -> ActionsScreen(p, onTapRow)
                p is PickPage -> PickScreen(p, onTapRow, onCancel = { onMenu() },
                    onNew = { feedback.tap(); tree?.let { pickNew(it, p) } },
                    onDone = { feedback.tap(); tree?.let { pickDone(it, p) } })
                p is ThemePage -> ThemeScreen(p, onTapRow)
                p is EqPage -> EqScreen(p, onTapRow)
                // マスをタップで選ぶ。選んでいるマスをもう一度タップで、その日の曲目
                p is CdPage -> CdScreen(p, cdActions(p, Cd.state, {}), onTapRow)
                p is HistoryPage -> HistoryScreen(p) { day ->
                    feedback.tap()
                    if (day == p.selected) openDay(day) else p.selected = day
                }
                p is NamePage -> Column(Modifier.fillMaxSize()) {
                    TitleBar(p.title, "", false)
                    NameField(p.initial) { name -> if (!name.isNullOrBlank()) p.done(name) }
                }
                p is CdCoverPage -> CdCoverScreen(p.pick, touch = !FeedbackSettings.wheel.value,
                    onMove = { d -> if (p.pick.scroll(d)) feedback.tap() }, onUse = { cdCoverSelect(p) },
                    titleBar = { right -> TitleBar(p.pick.album.release.title, right, false) },
                    message = { Message(it) })
                p is PhotoPage -> PhotoPickScreen(p.pick, touch = !FeedbackSettings.wheel.value,
                    onMove = { d -> if (p.pick.scroll(d)) feedback.tap() }, onUse = { photoSelect(p) },
                    titleBar = { right -> TitleBar(p.pick.artist, right, false) },
                    message = { Message(it) })
                p is SongInfoPage -> SongInfoScreen(p.flow, onClose = { onMenu() },
                    onMove = { d -> if (p.flow.scroll(d)) feedback.tap() }) { i -> feedback.tap(); onTapSongInfo(p, i) }
            }
        }
        // 画面1枚分の見た目。全画面（再生中）はジャケットの色、ほかは枠付き。
        // 一番上が全画面のときに下に描く枠付きの画面は、ふだんの余白も付ける
        // 全画面の背景は外側と同じ色なので、ふだんは塗らない（塗ると下の操作との境目に段がつく）。なぞっている間だけ塗る
        fun pageFrame(p: Page, opaque: Boolean): Modifier {
            val pFull = (p == NowPlayingPage || p == SpectrumPage) && state != null
            return when {
                pFull && !opaque -> Modifier
                pFull -> Modifier.background(Brush.verticalGradient(listOf(NowPlayingBackdrop.top.value, NowPlayingBackdrop.bottom.value)))
                else -> (if (full) Modifier.background(theme.body).padding(start = 20.dp, end = 20.dp, top = 24.dp) else Modifier)
                    .clip(RoundedCornerShape(16.dp))
                    .border(6.dp, theme.bezel, RoundedCornerShape(16.dp))
                    .background(theme.screen)
                    .padding(6.dp)
            }
        }
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .onSizeChanged { swipeW = it.width.toFloat().coerceAtLeast(1f) }
                    // 右へなぞると、指について画面が動き、離すと1つ上へ（ロック中・一番上では何もしない）。
                    // どの画面でも、どこから触り始めても。横になぞって使う部品（音量のバー・名前の入力）の上では戻らない
                    .swipeBack({ !Guard.locked.value && stack.size > 1 },
                        onDrag = { dx -> swipeScope.launch { swipeX.snapTo((swipeX.value + dx).coerceIn(0f, swipeW)) } },
                        onEnd = { v -> endSwipe(v) })
            ) {
                val under = if (swipeX.value > 0f && stack.size > 1) stack[stack.size - 2] else null
                listOfNotNull(under, page).forEach { p ->
                    key(p) {
                        val top = p === page
                        Box(
                            Modifier.fillMaxSize()
                                .graphicsLayer {
                                    // 下の画面は少し左から出てくる
                                    translationX = if (top) swipeX.value else -(swipeW - swipeX.value) * SWIPE_PARALLAX
                                }
                                .then(pageFrame(p, opaque = !top || swipeX.value > 0f))
                        ) {
                            PageBody(p)
                            // 下の画面は、上の画面がどくほど明るくなる
                            if (!top) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = SWIPE_DIM * (1f - swipeX.value / swipeW))))
                        }
                    }
                }
                // ロック中は画面に触っても効かない（上に錠の印）
                if (Guard.locked.value) LockShade(true) { show(LOCKED_NOTICE) }
                if (notice.isNotEmpty()) {
                    Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                            .background(theme.bezel.copy(alpha = 0.85f)).padding(12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(notice, color = Color.White, fontSize = 15.sp) }
                }
            }
            Spacer(Modifier.height(if (showWheel) 20.dp else 14.dp))
            val menuHold = {
                view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                if (!openAdmin()) show("Admin app not installed")
            }
            // 全画面のときは、下の操作は左右に余白を取る（画面の端に付けない）
            val controls = if (full) Modifier.padding(horizontal = 20.dp) else Modifier
            if (!showWheel) Box(controls) {
                TouchBar(
                    onMenu = { feedback.tap(); onMenu() }, onMenuHold = menuHold,
                    onPrev = { feedback.tap(); controller?.seekToPrevious() },
                    onNext = { feedback.tap(); controller?.seekToNext() },
                    // 全画面では下の再生中の帯を出さないので、再生・一時停止をここに
                    play = if (full) PlayKey(state?.isPlaying == true) { feedback.tap(); onPlayPause() } else null,
                    onSeekHold = { dir, ms -> state?.seekBy(dir, ms) },
                )
                if (Guard.locked.value) LockShade(false) { show(LOCKED_NOTICE) }
            } else ClickWheel(
                onScroll = onScroll,
                onSelect = onSelect,
                onMenu = onMenu,
                onMenuHold = menuHold,
                onPrev = { controller?.seekToPrevious() },
                onNext = { controller?.seekToNext() },
                onPlayPause = onPlayPause,
                modifier = Modifier.width(wheelSize),
                onCenterDown = { feedback.centerDown() },
                onCenterUp = { feedback.centerUp() },
                onButtonDown = { feedback.buttonDown() },
                onSelectHold = onSelectHold,
                onSeekHold = { dir, ms -> state?.seekBy(dir, ms) },
                locked = Guard.locked.value,
                onLockedTouch = { show(LOCKED_NOTICE) },
            )
            // 右上のボタンでロックを掛けた・外したら知らせる
            LaunchedEffect(Guard.lockToggledAt.longValue) {
                if (Guard.lockToggledAt.longValue != 0L) show(if (Guard.locked.value) LOCKED_NOTICE else "Unlocked")
            }
            // ホイールの下に浮かぶ帯: 再生中は再生中の曲、そうでなければ最後に聴いた曲。タップで再生中の画面へ
            // 全画面の再生画面では出さない（同じ曲が上に大きく出ている）
            Spacer(Modifier.height(14.dp))
            // 再生の並びの今の曲がカードから消えていて、鳴っていなければ、カードにある最後に聴いた曲を出す
            val queueRow = state?.currentId?.let { rowById[it] }
            val fromQueue = state != null && state.count > 0 && (state.isPlaying || queueRow != null)
            // 全画面では帯を出さないが、同じ高さを空けておく（上のボタンの場所が画面で変わらないように）。
            // 裏で曲情報を取っている間は、そこに帯を出す（「Tap the bar below」で開けるように）
            if (full && background == null) Spacer(Modifier.height(with(LocalDensity.current) { miniH.toDp() }))
            else Box(controls.onSizeChanged { if (!full && it.height > 0) miniH = it.height }) {
                MiniPlayer(state.takeIf { fromQueue }, lastPlayed, queueRow,
                    onOpen = { feedback.tap(); if (page != NowPlayingPage) openMini(lastPlayed, fromQueue) }, onPlayPause = onPlayPause,
                    task = background?.status,
                    onTask = { feedback.tap(); background?.let { f -> background = null; stack.add(SongInfoPage(f)) } })
                if (Guard.locked.value) LockShade(false) { show(LOCKED_NOTICE) }
            }
        }
    }
}

// ---------- 画面の部品 ----------

/** ロック中の覆い: 下にあるものに触らせない。[badge] なら上に錠の印を出す */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.LockShade(badge: Boolean, onTouch: () -> Unit) {
    val theme = ThemeStore.current
    Box(Modifier.matchParentSize().pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false).consume()
            onTouch()
            do {
                val e = awaitPointerEvent()
                e.changes.forEach { it.consume() }
            } while (e.changes.any { it.pressed })
        }
    }) {
        if (badge) Text("🔒", fontSize = 16.sp, color = theme.ink,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).clip(CircleShape)
                .background(theme.titleBar.copy(alpha = 0.9f)).padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

@Composable
private fun TitleBar(title: String, right: String, playing: Boolean) {
    val theme = ThemeStore.current
    Row(
        Modifier.fillMaxWidth().height(44.dp).background(theme.titleBar).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (playing) "▶" else "", color = theme.accent, fontSize = 14.sp, modifier = Modifier.size(20.dp))
        Text(
            title, Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = theme.ink,
            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(right, color = theme.subText, fontSize = 14.sp, textAlign = TextAlign.End,
            modifier = Modifier.size(width = 56.dp, height = 20.dp))
    }
}

@Composable
private fun Message(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, fontSize = 17.sp, color = ThemeStore.current.subText)
    }
}

/** 薄い行の濃さ */
private const val DIM_ALPHA = 0.45f

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun ListRow(label: String, trailing: String, selected: Boolean, height: Int = 52, sub: String? = null,
                    icon: MenuIcon? = null, lead: String? = null, playing: Boolean? = null, dim: Boolean = false,
                    art: RowArtSource? = null,
                    heart: Boolean? = null, onHeart: (() -> Unit)? = null,
                    onLongClick: (() -> Unit)? = null, onClick: (() -> Unit)? = null) {
    val theme = ThemeStore.current
    Row(
        Modifier.fillMaxWidth().height(if (art != null) maxOf(height, ART_ROW).dp else if (sub != null) maxOf(height, 62).dp else height.dp)
            .background(if (selected) theme.accent else theme.screen)
            // 曲の行は指で長押しするとお気に入りの付け外し
            .then(if (onClick != null) Modifier.combinedClickable(onLongClick = onLongClick, onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowLead(lead, playing, selected)
        if (art != null) {
            RowArt(art.album, art.photoDirs)
            Spacer(Modifier.width(14.dp))
        }
        if (icon != null) {
            MenuIconView(icon, if (selected) theme.onAccent else theme.accent, Modifier.size(26.dp))
            Spacer(Modifier.width(16.dp))
        }
        RowLabel(label, sub, selected, dim, Modifier.weight(1f))
        if (heart != null) RowHeart(heart, selected, onHeart)
        if (trailing.isNotEmpty()) Text(trailing, color = if (selected) theme.onAccent else theme.subText, fontSize = 17.sp)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(theme.divider))
}

/** ジャケットのある行（Artists）の高さ */
private const val ART_ROW = 64

/**
 * 行の左の丸い絵: アーティストの写真（[photoDirs] のフォルダの artist.jpg）、なければ [albumId] のジャケット。
 * まだ読めていないあいだは ♪
 */
@Composable
private fun RowArt(albumId: String, photoDirs: List<String>) {
    val theme = ThemeStore.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val rev = ArtStore.photoRevision.intValue // 写真を選び直したら読み直す
    var art by remember(albumId, photoDirs, rev) { mutableStateOf(ArtStore.cachedPhotoOr(photoDirs, albumId)) }
    LaunchedEffect(albumId, photoDirs, rev) {
        if (art == null) art = ArtStore.artistPhoto(context, photoDirs) ?: ArtStore.thumb(context, albumId)
    }
    Box(Modifier.size(46.dp).clip(CircleShape).background(theme.art), contentAlignment = Alignment.Center) {
        val a = art
        if (a != null) androidx.compose.foundation.Image(a, null, Modifier.fillMaxSize(),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else Text("♪", fontSize = 20.sp, color = theme.artNote)
    }
}

/** 行の名前と副題。[dim] は薄い行（ファイルが見つからない曲）。選んでいる間は読めるように濃く */
@Composable
private fun RowLabel(label: String, sub: String?, selected: Boolean, dim: Boolean, modifier: Modifier) {
    val theme = ThemeStore.current
    Column(modifier.alpha(if (dim && !selected) DIM_ALPHA else 1f)) {
        Text(label, color = if (selected) theme.onAccent else theme.ink,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // 副題（アルバムのアーティスト、曲のアーティスト）。Apple Music と同じく名前の下に小さく
        if (sub != null) Text(sub, color = if (selected) theme.onAccent.copy(alpha = 0.8f) else theme.subText,
            fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 行のハート（[heart] が true = ♥、false = ♡）。タップで付け外し。指で押しやすいように広めに取る */
@Composable
private fun RowHeart(heart: Boolean, selected: Boolean, onHeart: (() -> Unit)?) {
    val theme = ThemeStore.current
    Box(
        Modifier.size(HEART_TOUCH_DP.dp).then(if (onHeart != null) Modifier.clickable(onClick = onHeart) else Modifier),
        contentAlignment = Alignment.Center,
    ) { Text(if (heart) "♥" else "♡", color = if (selected) theme.onAccent else theme.subText, fontSize = 19.sp) }
}

/**
 * 行の左の欄: 今の曲なら小さなバー（[playing] が true = 鳴っている、false = 止まっている。null なら違う曲）、
 * そうでなければ曲番号など（[lead]）。どちらもなければ何も置かない
 */
@Composable
private fun RowLead(lead: String?, playing: Boolean?, selected: Boolean) {
    val theme = ThemeStore.current
    when {
        playing != null -> Box(Modifier.width(30.dp)) {
            PlayingBars(playing, if (selected) theme.onAccent else theme.accent, Modifier.size(width = 16.dp, height = 14.dp))
        }
        lead != null -> Text(lead, Modifier.width(30.dp), color = if (selected) theme.onAccent else theme.subText, fontSize = 15.sp)
    }
}

/** 選択行が画面外に出たら、はみ出したぶんだけスクロールする */
@Composable
private fun FollowSelection(ls: LazyListState, selected: Int) {
    LaunchedEffect(ls, selected) {
        // 行の高さがそろっていない画面（トップのジャケットなど）でも合うように、実際の位置で決める
        val info = ls.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == selected }
        val end = info.viewportEndOffset
        when {
            item != null && item.offset >= 0 && item.offset + item.size <= end -> Unit // 全部見えている
            item == null && selected < ls.firstVisibleItemIndex -> ls.scrollToItem(selected)
            item != null && item.offset < 0 -> ls.scrollToItem(selected)
            else -> {
                // 下にはみ出す・見えていない: 下の端にそろえる
                if (item == null) ls.scrollToItem(selected)
                val now = ls.layoutInfo.visibleItemsInfo.firstOrNull { it.index == selected } ?: return@LaunchedEffect
                val over = now.offset + now.size - ls.layoutInfo.viewportEndOffset
                if (item == null) ls.scrollBy(-(ls.layoutInfo.viewportEndOffset - now.size - now.offset).toFloat().coerceAtLeast(0f))
                else if (over > 0) ls.scrollBy(over.toFloat())
            }
        }
    }
}

@Composable
private fun BrowseScreen(page: BrowsePage, entries: List<Entry>, state: PlayerState?, fastAt: Long, tiles: RootTiles,
                         hearts: HeartBook, onHold: (Entry) -> Unit = {}, onHeart: (Heart) -> Unit = {}, onOpen: (Entry) -> Unit) {
    if (page.isRoot) { RootScreen(page, entries, tiles, onHold, onOpen); return }
    if (page.grid) { AlbumGridScreen(page, entries, onHold, onOpen); return }
    val header = hasAlbumHeader(page)
    // 見出しがあるとき、1曲目を選んでいる間は見出しごと見せる
    FollowSelection(page.listState, if (!header) page.selected else if (page.selected == 0) 0 else page.selected + 1)
    // 速く回している間（と止めてから少し）は、選んでいる行の頭文字を大きく出す
    var showLetter by remember { mutableStateOf(false) }
    LaunchedEffect(fastAt) {
        if (fastAt == 0L) return@LaunchedEffect
        showLetter = true
        kotlinx.coroutines.delay(LETTER_MS)
        showLetter = false
    }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        TitleBar(
            title = page.listing.dir.name,
            right = if (page.kind == ListKind.Playlists) "" else page.listing.size.toString(),
            playing = state?.isPlaying == true,
        )
        if (page.listing.size == 0 && page.kind != ListKind.Playlists) {
            Message(emptyMessage(page.kind))
            return@Column
        }
        TagDb.statsRevision // お気に入り・回数が変わったら描き直す
        // この画面でハートをタップした行（外したあとも ♡ を残す）
        val touched = remember(page) { mutableStateListOf<String>() }
        LazyColumn(Modifier.fillMaxSize(), state = page.listState) {
            if (header) item { AlbumHeader(page.listing) }
            itemsIndexed(entries) { i, entry ->
                BrowseRow(page, entry, i, header, state, RowHearts(hearts, touched, onHeart), onHold, onOpen)
            }
        }
    }
    val letter = entries.getOrNull(page.selected)?.takeIf { it is FolderEntry || it is TrackEntry }?.let { initialOf(labelOf(page, it)) }
    LetterBubble(showLetter, letter, Modifier.align(Alignment.Center))
    }
}

/** アルバム（タグのアルバムか、曲だけが入ったフォルダ）を開いたときは、上にジャケットと年・形式を出す */
private fun hasAlbumHeader(page: BrowsePage): Boolean =
    page.kind == ListKind.Folder && page.listing.folders.isEmpty() && page.listing.tracks.isNotEmpty() &&
        (page.listing.dir.id.startsWith(Catalog.ALBUM) || !page.listing.dir.id.startsWith("wheel:"))

/** 速く回している間に出す、選んでいる行の大きな頭文字 */
@Composable
private fun LetterBubble(show: Boolean, letter: String?, modifier: Modifier) {
    androidx.compose.animation.AnimatedVisibility(show && letter != null, modifier,
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(80)), exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(250))) {
        Box(Modifier.size(120.dp).background(Color(0xCC1B1F24), RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
            Text(letter ?: "", color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/**
 * アルバムが並ぶ画面（Apple Music のアーティストの画面のように）: 上に丸いジャケットと名前、「再生」「シャッフル」、
 * その下にジャケットを2列で並べ、アルバムでないフォルダ（「All Songs」など）は一番下に1行ずつ。
 * 見出しとジャケットの1段は、どちらも画面のちょうど半分の高さにする（ホイールなしの縦に長い画面では3分の1）。
 * こうすると、画面にはいつも見出しと段がぴったり収まり、ジャケットが画面の端で切れない。
 * アーティストの画面では、ジャケットの下にアルバムの年。ほかの画面ではアーティスト
 */
@Composable
private fun AlbumGridScreen(page: BrowsePage, entries: List<Entry>, onHold: (Entry) -> Unit, onOpen: (Entry) -> Unit) {
    val albums = entries.count { it is FolderEntry && it.doc.id in page.albums }
    val others = entries.size - 2 - albums
    TagDb.statsRevision
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widest = (maxWidth - 40.dp) / 2
        val perScreen = GridLayout.rowsPerScreen(maxHeight / (widest + TILE_LABEL + 12.dp))
        // 1段の高さは px で切り捨ててから dp に戻す（足すと画面の高さを超えないように）
        val density = androidx.compose.ui.platform.LocalDensity.current
        val row = with(density) { (constraints.maxHeight / perScreen).toDp() }
        val side = minOf(widest, row - TILE_LABEL - 12.dp)
        val layout = GridLayout(albums, others, GridLayout.blockRows(others, (OTHER_ROW * others) / row, perScreen))
        FollowSelection(page.listState, layout.itemOf(page.selected))
        LazyColumn(Modifier.fillMaxSize(), state = page.listState) {
            item { GridHeader(page, (entries.getOrNull(2) as? FolderEntry)?.doc, Modifier.height(row), onOpen) }
            items(layout.tiles) { r ->
                TileRow(page, entries, r, side, Modifier.height(row), onHold, onOpen)
            }
            // 一番下の1行ずつのフォルダは、まとめて何段か分の高さの箱に入れる（ジャケットの段がずれないように）
            if (layout.blockRows > 0) item {
                Column(Modifier.fillMaxWidth().height(row * layout.blockRows)) {
                    repeat(others) { OtherRow(page, entries, 2 + albums + it, onOpen) }
                }
            } else items(others) { OtherRow(page, entries, 2 + albums + it, onOpen) }
        }
    }
}

/** 一番下のフォルダの1行の高さ（行と区切り線） */
private val OTHER_ROW = 53.dp

@Composable
private fun OtherRow(page: BrowsePage, entries: List<Entry>, i: Int, onOpen: (Entry) -> Unit) {
    val e = entries[i]
    ListRow(labelOf(page, e), "›", i == page.selected) { page.selected = i; onOpen(e) }
}

/** ジャケット2つの1段（[r]） */
@Composable
private fun TileRow(page: BrowsePage, entries: List<Entry>, r: GridLayout.Tiles, side: androidx.compose.ui.unit.Dp,
                    modifier: Modifier, onHold: (Entry) -> Unit, onOpen: (Entry) -> Unit) {
    val withYear = page.listing.dir.id.startsWith(Catalog.ARTIST)
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            for (k in 0..1) {
                val idx = 2 + r.first + k
                val e = if (k < r.count) entries.getOrNull(idx) as? FolderEntry else null
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (e != null) AlbumTile(e.doc, idx == page.selected, Modifier.width(side),
                        onLongClick = { page.selected = idx; onHold(e) },
                        sub = if (withYear) yearOf(e.doc.id) else null) { page.selected = idx; onOpen(e) }
                }
            }
        }
    }
}

/** ジャケットの下の文字（アルバム名と副題）の高さ */
private val TILE_LABEL = 44.dp

/** アルバムの年（1曲目のタグ）。なければ空 */
private fun yearOf(albumId: String): String =
    Catalog.tileTracks(Catalog.rows(null), albumId).firstNotNullOfOrNull { r -> TagDb.track(r.id)?.year?.takeIf { it > 0 } }
        ?.toString().orEmpty()

/** アルバムが並ぶ画面の上: 丸いジャケット（最初のアルバム）、名前、「再生」「シャッフル」のボタン */
@Composable
private fun GridHeader(page: BrowsePage, cover: Doc?, modifier: Modifier, onOpen: (Entry) -> Unit) {
    val theme = ThemeStore.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var art by remember(cover?.id) { mutableStateOf(cover?.let { ArtStore.cachedThumb(it.id) }) }
    LaunchedEffect(cover?.id) { if (art == null && cover != null) art = ArtStore.thumb(context, cover.id) }
    Column(modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(72.dp).clip(androidx.compose.foundation.shape.CircleShape).background(theme.art),
            contentAlignment = Alignment.Center) {
            val a = art
            if (a != null) androidx.compose.foundation.Image(a, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            else Text("♪", fontSize = 28.sp, color = theme.artNote)
        }
        Text(page.listing.dir.name, color = theme.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, bottom = 12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(PlayAllEntry to "▶  Play", ShuffleAllEntry to "⇄  Shuffle").forEachIndexed { i, (e, label) ->
                val sel = page.selected == i
                Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(22.dp))
                    .background(if (sel) theme.accent else theme.divider)
                    .clickable { page.selected = i; onOpen(e) }, contentAlignment = Alignment.Center) {
                    Text(label, color = if (sel) theme.onAccent else theme.accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** トップに出す「Recently Added」のアルバムの数（2列×3段） */
private const val RECENT_TILES = 6

private fun iconOf(e: Entry): MenuIcon? = when (e) {
    NowPlayingEntry -> MenuIcon.NowPlaying; PlaylistsEntry -> MenuIcon.Playlists; ArtistsEntry -> MenuIcon.Artists
    AlbumsEntry -> MenuIcon.Albums; SongsEntry -> MenuIcon.Songs; GenresEntry -> MenuIcon.Genres
    FoldersEntry -> MenuIcon.Folders; HistoryEntry -> MenuIcon.History; CdEntry -> MenuIcon.Cd; SettingsEntry -> MenuIcon.Settings
    VisualizerEntry -> MenuIcon.Visualizer; else -> null
}

/**
 * トップ（Apple Music のライブラリの画面のように）: アイコンつきのメニューの行、その下に
 * 「Recently Added」として最近入ったアルバムのジャケットを2列で並べる。ホイールは行からジャケットへ続けて動く。
 */
@Composable
private fun RootScreen(page: BrowsePage, entries: List<Entry>, tiles: RootTiles,
                       onHold: (Entry) -> Unit, onOpen: (Entry) -> Unit) {
    val theme = ThemeStore.current
    val menuCount = entries.size - tiles.played.size - tiles.added.size
    // 項目の並び: メニュー（1行1項目）、見出し、ジャケット2つで1項目、見出し、ジャケット…
    val sections = listOf("Recently Played" to tiles.played.size, "Recently Added" to tiles.added.size).filter { it.second > 0 }
    fun itemOf(sel: Int): Int {
        if (sel < menuCount) return sel
        var item = menuCount
        var first = menuCount
        for ((_, n) in sections) {
            if (sel < first + n) return item + 1 + (sel - first) / 2
            item += 1 + (n + 1) / 2
            first += n
        }
        return item
    }
    FollowSelection(page.listState, itemOf(page.selected))
    // 「Library」の題は出さない（中身のない見出しなので）
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = page.listState) {
            itemsIndexed(entries.take(menuCount)) { i, e ->
                ListRow(menuLabel(e) ?: "", "›", i == page.selected, icon = iconOf(e)) { page.selected = i; onOpen(e) }
            }
            var first = menuCount
            for ((title, n) in sections) {
                val start = first
                item {
                    Text(title, color = theme.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 14.dp, top = 18.dp, bottom = 8.dp))
                }
                items((n + 1) / 2) { r ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (k in 0..1) {
                            val idx = start + r * 2 + k
                            val e = if (r * 2 + k < n) entries.getOrNull(idx) as? FolderEntry else null
                            if (e == null) Spacer(Modifier.weight(1f))
                            else AlbumTile(e.doc, idx == page.selected, Modifier.weight(1f),
                                onLongClick = { page.selected = idx; onHold(e) }) { page.selected = idx; onOpen(e) }
                        }
                    }
                }
                first += n
            }
        }
    }
}

/**
 * アルバムの画面の上（Apple Music のアルバムの画面のように）: 大きなジャケット、アルバム名、アーティスト、
 * 「ジャンル · 年」、形式（「Lossless」の印と「FLAC · 44.1 kHz / 16-bit」）。タグは1曲目から、形式は全曲から（違えば幅で）。
 */
@Composable
private fun AlbumHeader(l: Listing) {
    val theme = ThemeStore.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val first = l.tracks.first()
    val dir = l.trackDirs?.firstOrNull() ?: l.dir
    val t = TagDb.track(first.id)
    var art by remember(first.id) { mutableStateOf(ArtStore.cachedFull(first.id)?.image) }
    var info by remember(first.id) { mutableStateOf<List<AudioInfo.Info>>(emptyList()) }
    LaunchedEffect(first.id) {
        val tree = WheelLibrary.tree(context) ?: return@LaunchedEffect
        val item = llm.slop.sockhop.ui.MusicTree.item(tree, first, dir)
        art = ArtStore.full(context, item)?.image
        // 形式は曲ごとに違うことがあるので全曲を読む（違えば幅で出す）
        info = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            l.tracks.mapNotNull { AudioInfo.read(context, llm.slop.sockhop.ui.MusicTree.docUri(tree, it.id), it.name) }
        }
    }
    val album = if (l.dir.id.startsWith(Catalog.ALBUM)) l.dir.name else t?.album?.trim()?.ifEmpty { null } ?: l.dir.name
    val artist = t?.let { it.albumArtist.trim().ifEmpty { it.artist.trim() } }.orEmpty()
    val meta = listOfNotNull(t?.genre?.trim()?.ifEmpty { null }, t?.year?.takeIf { it > 0 }?.toString()).joinToString(" · ")
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(150.dp).shadow(8.dp, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp)).background(theme.art),
            contentAlignment = Alignment.Center) {
            val a = art
            if (a != null) androidx.compose.foundation.Image(a, album, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            else Text("♪", fontSize = 40.sp, color = theme.artNote)
        }
        Spacer(Modifier.height(10.dp))
        Text(album, color = theme.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (artist.isNotEmpty()) Text(artist, color = theme.accent, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (meta.isNotEmpty()) Text(meta, color = theme.subText, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        info.takeIf { it.isNotEmpty() }?.let { i ->
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                AudioInfo.badge(i)?.let { b ->
                    Text(b, color = theme.subText, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.border(1.dp, theme.subText, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(AudioInfo.format(i), color = theme.subText, fontSize = 12.sp)
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(theme.divider))
}

/** トップのジャケットの並び: 最近聴いたアルバムと、最近入ったアルバム */
private class RootTiles(val played: List<Doc> = emptyList(), val added: List<Doc> = emptyList())

/** 下の帯に出す文字。[sub] は2行目（アーティスト・「Last played」・裏の曲情報の進み具合） */
private class BarText(val title: String, val sub: String, val key: String?, val queued: Boolean, val playing: Boolean)

/**
 * 曲名とアーティストはタグ（データベース）から。立ち上げ直したあとの再生の並びは、ファイル名しか持っていないため。
 * 止まっているときの再生の並びの今の曲は、最後に聴いた曲。出すものがなければ null
 */
private fun barText(state: PlayerState?, last: Catalog.Row?, current: Catalog.Row?, task: String?): BarText? {
    if (state != null && state.count > 0) {
        val artist = (current?.byline ?: state.artist).takeIf { it != Catalog.UNKNOWN_ARTIST }.orEmpty()
        val sub = task ?: if (state.isPlaying) artist else listOf("Last played", artist).filter { it.isNotEmpty() }.joinToString(" · ")
        return BarText(current?.label ?: state.title, sub, state.currentId, queued = true, playing = state.isPlaying)
    }
    if (last == null && task == null) return null
    val artist = last?.byline?.takeIf { it != Catalog.UNKNOWN_ARTIST }.orEmpty()
    val sub = task ?: listOf("Last played", artist).filter { it.isNotEmpty() }.joinToString(" · ")
    return BarText(last?.label ?: SongInfoFlow.GET, sub, last?.id, queued = false, playing = false)
}

/** 下の帯のジャケット（再生の並びの今の曲か、最後に聴いた曲） */
@Composable
private fun BarArt(state: PlayerState?, last: Catalog.Row?, text: BarText) {
    val theme = ThemeStore.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var art by remember(text.key) { mutableStateOf(text.key?.let(ArtStore::cachedFull)?.image) }
    LaunchedEffect(text.key) {
        val tree = WheelLibrary.tree(context) ?: return@LaunchedEffect
        val item = if (text.queued) state?.currentItem else last?.let {
            llm.slop.sockhop.ui.MusicTree.item(tree, Doc(it.id, it.name, isDir = false), Doc(it.dirId, it.dirName, isDir = true))
        }
        item ?: return@LaunchedEffect
        art = ArtStore.full(context, item)?.image
    }
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)).background(theme.art), contentAlignment = Alignment.Center) {
        val a = art
        if (a != null) androidx.compose.foundation.Image(a, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else Text("♪", fontSize = 18.sp, color = theme.artNote)
    }
}

/**
 * 下の帯（Apple Music の画面の下の、再生中の曲の帯）。ジャケット・曲名・アーティストと、再生／一時停止。
 * 鳴らす曲がないときは、最後に聴いた曲を出す（タップでその続きから鳴らす）。どちらもなければ出さない。
 * 裏で曲情報を取っている間（[task]）は、2行目にその進み具合を出し、帯のタップでその画面を開く
 */
@Composable
private fun MiniPlayer(state: PlayerState?, last: Catalog.Row?, current: Catalog.Row?, onOpen: () -> Unit, onPlayPause: () -> Unit,
                       task: String? = null, onTask: () -> Unit = {}) {
    val theme = ThemeStore.current
    val text = barText(state, last, current, task) ?: return
    Row(Modifier.fillMaxWidth().shadow(10.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).background(theme.screen)
        .border(1.dp, theme.bezel, RoundedCornerShape(16.dp))
        .clickable(onClick = if (task != null) onTask else onOpen).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        BarArt(state, last, text)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(text.title, color = theme.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text.sub, color = if (task != null) theme.accent else theme.subText, fontSize = 13.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
        // 再生／一時停止（鳴らす曲がないときは ▶ で最後に聴いた曲を鳴らす）
        val onButton = when {
            text.queued -> onPlayPause
            last == null -> onTask
            else -> onOpen
        }
        Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .clickable(onClick = onButton), contentAlignment = Alignment.Center) {
            Text(if (text.playing) "❚❚" else "▶", color = theme.ink, fontSize = 18.sp)
        }
    }
}

/** ジャケットのタイル: 正方形のジャケット、下にアルバム名とアーティスト。選んでいると枠が付く */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AlbumTile(doc: Doc, selected: Boolean, modifier: Modifier, onLongClick: () -> Unit, sub: String? = null,
                      onClick: () -> Unit) {
    val theme = ThemeStore.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var art by remember(doc.id) { mutableStateOf(ArtStore.cachedThumb(doc.id)) }
    LaunchedEffect(doc.id) { if (art == null) art = ArtStore.thumb(context, doc.id) }
    val shape = RoundedCornerShape(8.dp)
    Column(modifier.combinedClickable(onLongClick = onLongClick, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).background(theme.art),
            contentAlignment = Alignment.Center) {
            val a = art
            if (a != null) androidx.compose.foundation.Image(a, doc.name, Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            else Text("♪", fontSize = 32.sp, color = theme.artNote)
            if (selected) Box(Modifier.fillMaxSize().border(4.dp, theme.accent, shape))
        }
        Text(doc.name, color = theme.ink, fontSize = 15.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        val line = sub ?: remember(doc.id) { Catalog.tileArtist(Catalog.rows(null), doc.id) }
        Text(line, color = theme.subText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 一覧の行の名前: メニューはその名前、アルバムや曲は一覧に付いた名前（タグの曲名）、なければファイル名 */
private fun labelOf(page: BrowsePage, e: Entry): String = menuLabel(e) ?: when (e) {
    is FolderEntry -> page.listing.names[e.doc.id] ?: e.doc.name
    is TrackEntry -> page.listing.names[e.doc.id] ?: e.doc.name.substringBeforeLast('.')
    is PlaylistEntry -> Playlists.nameOf(e.doc)
    else -> ""
}

/** 頭文字を出し続ける時間（最後に速く回してから） */
private const val LETTER_MS = 700L

/** 一覧の頭文字。英字は大文字、数字や記号で始まるものは「#」、ほかの文字（かな・漢字）はその1文字 */
internal fun initialOf(name: String): String? {
    val c = name.trimStart().firstOrNull() ?: return null
    return when {
        c.isLetter() -> c.uppercase()
        else -> "#"
    }
}


@Composable
private fun SettingsScreen(page: SettingsPage, state: PlayerState?, onTap: (Int) -> Unit) {
    // 自動停止の残りの分を出すので、ときどき時計を進める
    var now by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    LaunchedEffect(SleepTimer.endAt.longValue) { // 押した直後も、すぐ正しい残りを出す
        while (true) { now = android.os.SystemClock.elapsedRealtime(); delay(SETTINGS_TICK_MS) }
    }
    val onOff = { b: Boolean -> if (b) "On" else "Off" }
    val rows = listOf(
        // 順番どおり／ランダム、繰り返し（しない・全部・1曲）
        "Shuffle" to onOff(state?.shuffle == true),
        "Repeat" to when (state?.repeat) { Player.REPEAT_MODE_ALL -> "All"; Player.REPEAT_MODE_ONE -> "One"; else -> "Off" },
        // 目覚まし（好きな曲で、少しずつ大きく）と、音楽の自動停止（寝てしまっても止まる）
        "Alarm" to Alarm.summary(),
        "Sleep Timer" to SleepTimer.label(SleepTimer.endAt.longValue, now),
        "Theme" to "›",
        "EQ" to EqPresets[EqState.index.intValue].name,
        "Clicker" to onOff(FeedbackSettings.sound.value),
        "Vibration" to onOff(FeedbackSettings.vibration.value),
        // 画面の下のホイール。Off ならタップと下の帯で操作する
        "Click Wheel" to onOff(FeedbackSettings.wheel.value),
        // 横にしたときの画面: 左に日時、右に音のバー（Bars）か勉強用のタイマー（Timer）。Off なら縦のまま
        "Landscape" to LandscapeMode.current.value.label,
        // 画面が消えたらロック（▶❚❚ の長押しで外す）、ポケットの中では効かない
        "Auto Lock" to onOff(Guard.autoLock.value),
        "Pocket Guard" to onOff(Guard.pocket.value),
        // 曲名・アーティスト・ジャケットを、音から調べて書く（2.0.0）
        SongInfoFlow.GET to "›",
        // 曲名を手で変える（キーボード）。直前の1回（取得でも名前の変更でも）を元に戻す
        SongInfoFlow.RENAME to "›",
        SongInfoFlow.UNDO to "›",
    )
    val ls = rememberLazyListState()
    FollowSelection(ls, page.selected)
    Column(Modifier.fillMaxSize()) {
        TitleBar("Settings", "", false)
        LazyColumn(Modifier.fillMaxSize(), state = ls) {
            itemsIndexed(rows) { i, (label, value) -> ListRow(label, value, i == page.selected) { onTap(i) } }
        }
    }
}

/** 目覚ましの画面: 上に大きな時刻（時・分の上下の ▲▼ で変える。押し続けると続けて変わる）、下に行 */
@Composable
private fun AlarmScreen(page: AlarmPage, onTap: (Int) -> Unit, onStep: () -> Unit) {
    val context = LocalContext.current
    val theme = ThemeStore.current
    fun bump(dHour: Int, dMinute: Int) {
        Alarm.hour.intValue = Math.floorMod(Alarm.hour.intValue + dHour, HOURS)
        Alarm.minute.intValue = Math.floorMod(Alarm.minute.intValue + dMinute, MINUTES)
        Alarm.changed(context)
        onStep()
    }
    val rows = listOf(
        "Alarm" to (if (Alarm.enabled.value) "On" else "Off"),
        "Hour" to Alarm.hour.intValue.toString(),
        "Minute" to "%02d".format(Alarm.minute.intValue),
        "Repeat" to Alarm.repeat.value.label,
        "Music" to Alarm.musicLabel(),
    )
    Column(Modifier.fillMaxSize()) {
        TitleBar("Alarm", "", false)
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically) {
            TimeField(Alarm.hour.intValue.toString(), theme.ink, { bump(1, 0) }) { bump(-1, 0) }
            Text(":", color = theme.ink, fontSize = 52.sp, modifier = Modifier.padding(horizontal = 6.dp))
            TimeField("%02d".format(Alarm.minute.intValue), theme.ink, { bump(0, 1) }) { bump(0, -1) }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(rows) { i, (label, value) -> ListRow(label, value, i == page.selected) { onTap(i) } }
        }
    }
}

/** 時か分の数字と、上下の ▲▼（押し続けると続けて変わる） */
@Composable
private fun TimeField(value: String, ink: Color, onUp: () -> Unit, onDown: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RepeatKey("▲", ink, onUp)
        Text(value, color = ink, fontSize = 52.sp, fontWeight = FontWeight.Light)
        RepeatKey("▼", ink, onDown)
    }
}

@Composable
private fun RepeatKey(label: String, ink: Color, onStep: () -> Unit) {
    val step by rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()
    Box(
        Modifier.size(width = 72.dp, height = 36.dp).pointerInput(Unit) {
            detectTapGestures(onPress = {
                val job = scope.launch {
                    step()
                    delay(HOLD_FIRST_MS)
                    while (true) { step(); delay(HOLD_REPEAT_MS) }
                }
                tryAwaitRelease()
                job.cancel()
            })
        },
        contentAlignment = Alignment.Center,
    ) { Text(label, color = ink.copy(alpha = 0.6f), fontSize = 20.sp) }
}

/** 足す先を選ぶ画面: 上に × ＋（左）と ✓（右）、プレイリストの行（○・ジャケット・名前）、下に「New Playlist…」「Add」と数 */
@Composable
private fun PickScreen(page: PickPage, onTap: (Int) -> Unit, onCancel: () -> Unit, onNew: () -> Unit, onDone: () -> Unit) {
    val theme = ThemeStore.current
    val ls = rememberLazyListState()
    FollowSelection(ls, page.selected)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(48.dp).background(theme.titleBar).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            BarButton("✕", onCancel)
            BarButton("＋", onNew)
            Text("Add to Playlist", Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = theme.ink,
                textAlign = TextAlign.Center, maxLines = 1)
            Spacer(Modifier.width(44.dp))
            BarButton("✓", onDone, strong = page.checked.isNotEmpty())
        }
        LazyColumn(Modifier.fillMaxSize(), state = ls) {
            item {
                Text(page.title, color = theme.subText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            itemsIndexed(page.lists, key = { _, d -> d.id }) { i, d ->
                PickRow(d, page.firsts[d.id], d.id in page.checked, d.id in page.full, i == page.selected) { onTap(i) }
            }
            item { ListRow("New Playlist…", "＋", page.selected == page.lists.size) { onTap(page.lists.size) } }
            item {
                val n = page.checked.size
                ListRow(if (n == 0) "Add" else "Add to $n", "✓", page.selected == page.lists.size + 1) { onTap(page.lists.size + 1) }
            }
            item {
                Text("Playlists (${page.lists.size})", color = theme.subText, fontSize = 14.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(16.dp))
            }
        }
    }
}

/** 上の帯の丸いボタン（✕ ＋ ✓） */
@Composable
private fun BarButton(label: String, onClick: () -> Unit, strong: Boolean = false) {
    val theme = ThemeStore.current
    Box(Modifier.size(44.dp).clip(CircleShape).background(if (strong) theme.accent else theme.screen).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) {
        Text(label, fontSize = 20.sp, color = if (strong) theme.onAccent else theme.ink)
    }
}

/** 足す先の行: ○（印を付けると ●に ✓）、ジャケット、名前。もう入っていれば下に「Added」 */
@Composable
private fun PickRow(doc: Doc, first: String?, checked: Boolean, full: Boolean, selected: Boolean, onClick: () -> Unit) {
    val theme = ThemeStore.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val album = remember(first) { first?.let(ArtStore::albumOf) }
    var art by remember(album) { mutableStateOf(album?.let(ArtStore::cachedThumb)) }
    LaunchedEffect(album) { if (art == null && album != null) art = ArtStore.thumb(context, album) }
    val ink = if (selected) theme.onAccent else theme.ink
    Row(Modifier.fillMaxWidth().height(64.dp).background(if (selected) theme.accent else theme.screen)
        .clickable(onClick = onClick).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(if (checked) theme.accent else Color.White)
            .border(2.dp, if (selected) theme.onAccent else theme.divider, CircleShape), contentAlignment = Alignment.Center) {
            if (checked) Text("✓", color = theme.onAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(14.dp))
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)).background(theme.art), contentAlignment = Alignment.Center) {
            val a = art
            if (a != null) androidx.compose.foundation.Image(a, null, Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            else Text("♪", fontSize = 20.sp, color = theme.artNote)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(Playlists.nameOf(doc), color = ink, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
            if (full) Text("Added", color = if (selected) theme.onAccent.copy(alpha = 0.8f) else theme.subText, fontSize = 13.sp)
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(theme.divider))
}

@Composable
private fun ActionsScreen(page: ActionsPage, onTap: (Int) -> Unit) {
    val ls = rememberLazyListState()
    FollowSelection(ls, page.selected)
    Column(Modifier.fillMaxSize()) {
        TitleBar(page.title, "", false)
        LazyColumn(Modifier.fillMaxSize(), state = ls) {
            if (page.sub.isNotEmpty()) item {
                Text(page.sub, color = ThemeStore.current.subText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            itemsIndexed(page.actions) { i, (label, _) -> ListRow(label, page.marks.getOrElse(i) { "" }, i == page.selected) { onTap(i) } }
        }
    }
}

/** CD の画面の行: できること（名前と動き） */
private fun cdActions(page: CdPage, s: CdState, close: () -> Unit, chooseCover: (CdAlbum) -> Unit = {}): List<Pair<String, () -> Unit>> = when (s) {
    is CdState.Ready -> listOfNotNull((if (s.already) "Import Again" else "Import CD") to { page.askStop = false; Cd.import() },
        if (s.album.needsCover) "Choose Cover" to { chooseCover(s.album) } else null,
        "Eject" to { Cd.eject() })
    // 「Import CD」と同じ行なので、もう一度押しただけでは止めない。聞いてから（上は「続ける」）
    is CdState.Importing -> if (page.askStop) {
        listOf("Keep Importing" to { page.askStop = false }, "Stop Importing" to { page.askStop = false; Cd.cancel() })
    } else {
        listOf("Stop Importing…" to { page.askStop = true; page.selected = 0 })
    }
    is CdState.Done -> listOf("OK" to close)
    is CdState.Failed -> listOf("Try Again" to { Cd.retry() }, "Eject" to { Cd.eject() })
    // 許可の画面が出なかった・閉じてしまったときに、もう一度出す
    CdState.Asking, CdState.Denied -> listOf("Allow the CD Drive…" to { Cd.ask() })
    else -> emptyList()
}

/** CD の画面の真ん中の案内（行がないとき） */
private fun cdMessage(s: CdState): String = when (s) {
    CdState.None -> "Connect a CD drive"
    CdState.Asking -> "Allow WheelPlayer to use\nthe CD drive"
    CdState.Denied -> "The CD drive wasn't allowed"
    CdState.NoDisc -> "Insert a music CD"
    is CdState.Reading -> s.what
    else -> ""
}

/** 取り込み終わりの1行: 何曲、AccurateRip で正しかった数、2回読みで確かだった数、あやしい数 */
private fun cdDoneLine(s: CdState.Done): String = listOfNotNull(
    "Imported ${s.songs} songs",
    s.accurate.takeIf { it > 0 }?.let { "$it accurate" },
    s.secure.takeIf { it > 0 }?.let { "$it secure" },
    s.suspicious.takeIf { it > 0 }?.let { "$it need checking" },
).joinToString(" · ")

/** 曲の行の右: 取り込んだ結果（AccurateRip で正しい「AR ✓」、2回読みで同じ「✓」、あやしい「!」） */
private fun cdMark(s: CdState, i: Int): String? = when {
    s is CdState.Done -> when (s.results.getOrNull(i)?.verdict) {
        llm.slop.sockhop.wheel.cd.RipResult.Verdict.ACCURATE -> "AR ✓"
        llm.slop.sockhop.wheel.cd.RipResult.Verdict.SUSPICIOUS -> "!"
        else -> "✓"
    }
    s is CdState.Importing && i < s.index -> "✓"
    else -> null
}

private fun cdLength(ms: Long): String = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)

/**
 * CD の画面: 上にジャケットとアルバム名、その下に「Import CD」などの行と曲目。
 * 取り込み中は、何曲目かと進み具合の棒
 */
@Composable
private fun CdScreen(page: CdPage, actions: List<Pair<String, () -> Unit>>, onTap: (Int) -> Unit) {
    val s = Cd.state
    val album = cdAlbumOf(s)
    val ls = rememberLazyListState()
    FollowSelection(ls, if (album != null) page.selected + 1 else page.selected)
    Column(Modifier.fillMaxSize()) {
        TitleBar("CD", album?.tracks?.size?.toString().orEmpty(), false)
        if (album == null && actions.isEmpty()) { Message(cdMessage(s)); return@Column }
        LazyColumn(Modifier.fillMaxSize(), state = ls) {
            if (album != null) item { CdHeader(album, s) }
            itemsIndexed(actions) { i, (label, _) -> ListRow(label, "", i == page.selected) { onTap(i) } }
            if (s is CdState.Failed) item { Message(s.message) } else if (album == null) item { Message(cdMessage(s)) }
            if (album != null) itemsIndexed(album.tracks) { i, _ -> CdTrackRow(album, i, s) }
        }
    }
}

private fun cdAlbumOf(s: CdState): CdAlbum? = when (s) {
    is CdState.Ready -> s.album
    is CdState.Importing -> s.album
    is CdState.Done -> s.album
    else -> null
}

/** CD の曲目の1行: 番号、曲名、長さ（取り込んだら ✓、取り込み中は左に動くバー） */
@Composable
private fun CdTrackRow(album: CdAlbum, i: Int, s: CdState) {
    val t = album.tracks[i]
    val now = s is CdState.Importing && s.index == i
    ListRow(t.title, cdMark(s, i) ?: cdLength(album.toc.lengthMs(album.toc.audioTracks[i])), false,
        sub = t.artist.takeIf { it.isNotEmpty() && it != album.release.artist }, lead = t.number.toString(), playing = if (now) true else null)
}

@Composable
private fun CdHeader(album: CdAlbum, s: CdState) {
    val theme = ThemeStore.current
    val art = remember(album) { album.cover?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
    val total = album.toc.audioTracks.sumOf { album.toc.lengthMs(it) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(120.dp).clip(RoundedCornerShape(8.dp)).background(theme.art), contentAlignment = Alignment.Center) {
            if (art != null) androidx.compose.foundation.Image(art, album.release.title, Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            else Text("◎", fontSize = 48.sp, color = theme.artNote)
        }
        Spacer(Modifier.height(8.dp))
        Text(album.release.title, color = theme.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(album.release.artist, color = theme.accent, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val line = when (s) {
            is CdState.Importing -> "Song ${s.index + 1} of ${album.tracks.size} · ${s.phase} ${(s.fraction * 100).toInt()}%"
            is CdState.Done -> cdDoneLine(s)
            is CdState.Ready -> if (s.already) "Already on the card" else "${album.tracks.size} songs · ${cdLength(total)}"
            else -> ""
        }
        Text(line, color = theme.subText, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        if (s is CdState.Importing) {
            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(theme.divider)) {
                Box(Modifier.fillMaxWidth(s.fraction).fillMaxHeight().background(theme.accent))
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(theme.divider))
}

/**
 * Play History: 日ごとの聴いた回数を、GitHub の草のように色の濃さで。縦のカレンダー（横に月〜日、下へ週）。
 * 下の帯に、選んだ日の回数と、その月・その年の合計
 */
@Composable
private fun HistoryScreen(page: HistoryPage, onTap: (java.time.LocalDate) -> Unit) {
    PlayDiary.revision // 数が変わったら描き直す
    val theme = ThemeStore.current
    val today = java.time.LocalDate.now()
    val start = History.start()
    val firstWeek = History.weekStart(start)
    val weeks = History.weekIndex(firstWeek, today) + 1
    val sel = page.selected
    val ls = rememberLazyListState(History.weekIndex(firstWeek, sel))
    FollowSelection(ls, History.weekIndex(firstWeek, sel))
    val best = PlayDiary.best(sel.year)
    Column(Modifier.fillMaxSize()) {
        TitleBar("Play History", "", false)
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)) {
            Spacer(Modifier.width(History.LABEL_DP.dp))
            History.WEEKDAYS.forEach {
                Text(it, Modifier.weight(1f), color = theme.subText, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 10.dp), state = ls) {
            items(weeks) { w ->
                val week = firstWeek.plusWeeks(w.toLong())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(History.weekLabel(week), Modifier.width(History.LABEL_DP.dp), color = theme.subText, fontSize = 12.sp,
                        maxLines = 1)
                    for (i in 0L until History.DAYS) {
                        val d = week.plusDays(i)
                        val inRange = !d.isBefore(start) && !d.isAfter(today)
                        val color = if (inRange) History.color(PlayDiary.level(PlayDiary.plays(d), best), theme.accent, theme.subText)
                            else Color.Transparent
                        val shape = RoundedCornerShape(5.dp)
                        Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp).clip(shape).background(color)
                            .then(if (d == sel) Modifier.border(2.5.dp, theme.ink, shape) else Modifier)
                            .then(if (inRange) Modifier.clickable { onTap(d) } else Modifier))
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().background(theme.titleBar).padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(History.dayLabel(sel), Modifier.weight(1f), color = theme.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                // 曲目が残っている日は「›」（真ん中で開く）
                val more = if (PlayDiary.songsOn(sel).isNotEmpty()) "  ›" else ""
                Text(History.playsLabel(PlayDiary.plays(sel)) + more, color = theme.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Text("${History.monthLabel(sel)}: ${History.playsLabel(PlayDiary.month(sel.year, sel.monthValue))}" +
                "   ·   ${sel.year}: ${History.playsLabel(PlayDiary.total(sel.year))}",
                color = theme.subText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SongInfoScreen(flow: SongInfoFlow, onClose: () -> Unit, onMove: (Int) -> Unit, onTap: (Int) -> Unit) {
    LaunchedEffect(flow.done) { if (flow.done) onClose() }
    val ls = rememberLazyListState()
    FollowSelection(ls, flow.selected)
    Column(Modifier.fillMaxSize()) {
        val covers = flow.covers
        TitleBar(flow.title, if (covers != null) "${flow.selected + 1} / ${flow.rows.size}" else "", false)
        val msg = flow.message
        val editing = flow.editing
        if (editing != null) NameField(editing, flow::submit)
        else if (msg != null) Message(msg)
        else if (covers != null) CoverPickScreen(covers, flow.selected, touch = !FeedbackSettings.wheel.value,
            onMove = onMove, onUse = { onTap(flow.selected) }, message = { Message(it) })
        else LazyColumn(Modifier.fillMaxSize(), state = ls) {
            itemsIndexed(flow.rows) { i, r -> ListRow(r.label, r.trailing, i == flow.selected, sub = r.sub) { onTap(i) } }
        }
    }
}

/**
 * 曲名を入力する欄（キーボードは Gboard）。開くとすぐキーボードが出る。キーボードの「完了」か、下の Save で決める。
 * やめるときは MENU（キーボードを閉じてから）
 */
@Composable
private fun NameField(initial: String, onDone: (String?) -> Unit) {
    val theme = ThemeStore.current
    var text by remember(initial) { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(initial) { focus.requestFocus() }
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        BasicTextField(text, { text = it }, singleLine = true,
            textStyle = TextStyle(color = theme.ink, fontSize = 20.sp),
            cursorBrush = SolidColor(theme.accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone(text.text) }),
            modifier = Modifier.fillMaxWidth().noSwipeBack().focusRequester(focus).border(2.dp, theme.accent, RoundedCornerShape(8.dp))
                .padding(12.dp))
        Spacer(Modifier.height(12.dp))
        ListRow("Save", "", true) { onDone(text.text) }
    }
}

@Composable
private fun ThemeScreen(page: ThemePage, onTap: (Int) -> Unit) {
    val theme = ThemeStore.current
    Column(Modifier.fillMaxSize()) {
        TitleBar("Theme", "${page.selected + 1} / ${Themes.size}", false)
        Themes.forEachIndexed { i, t ->
            val selected = i == page.selected
            // 48dp: nubia S2（1080×2400、480dpi）の画面パネルに、6行と下の説明が収まる高さ
            Row(
                Modifier.fillMaxWidth().height(48.dp)
                    .background(if (selected) theme.accent else theme.screen)
                    .clickable { onTap(i) }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 色見本: 本体・選択色
                Box(Modifier.size(22.dp).clip(CircleShape).background(t.body).border(1.dp, theme.divider, CircleShape))
                Spacer(Modifier.size(6.dp))
                Box(Modifier.size(22.dp).clip(CircleShape).background(t.accent).border(1.dp, theme.divider, CircleShape))
                Spacer(Modifier.size(12.dp))
                Text(t.name, color = if (selected) theme.onAccent else theme.ink,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, fontSize = 18.sp)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(theme.divider))
        }
        Spacer(Modifier.height(8.dp))
        Text("Center or tap: choose   MENU: cancel", Modifier.padding(horizontal = 14.dp), fontSize = 14.sp, color = theme.subText)
    }
}

@Composable
private fun EqScreen(page: EqPage, onTap: (Int) -> Unit) {
    val theme = ThemeStore.current
    val preset = EqPresets[page.selected]
    Column(Modifier.fillMaxSize()) {
        TitleBar("EQ", "${page.selected + 1} / ${EqPresets.size}", false)
        // 効き方のグラフ（横: 20Hz〜20kHz、縦: ±12dB）
        val curveColor = theme.accent
        val gridColor = theme.divider
        Canvas(Modifier.fillMaxWidth().height(96.dp).padding(horizontal = 14.dp, vertical = 10.dp)) {
            val w = size.width
            val h = size.height
            drawLine(gridColor, Offset(0f, h / 2), Offset(w, h / 2), 2f)
            listOf(100.0, 1000.0, 10000.0).forEach { f ->
                val x = (kotlin.math.log10(f / 20.0) / 3.0).toFloat() * w
                drawLine(gridColor, Offset(x, 0f), Offset(x, h), 1f)
            }
            val path = Path()
            val steps = 120
            for (i in 0..steps) {
                val f = 20.0 * Math.pow(1000.0, i / steps.toDouble())
                val db = responseDb(preset, f).coerceIn(-12.0, 12.0)
                val x = w * i / steps
                val y = (h / 2 - db / 12.0 * (h / 2)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, curveColor, style = Stroke(width = 3.dp.toPx()))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
            Text("Bass", fontSize = 12.sp, color = theme.subText)
            Spacer(Modifier.weight(1f))
            Text("Treble", fontSize = 12.sp, color = theme.subText)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(theme.divider))
        val listState = remember { LazyListState(page.selected) }
        FollowSelection(listState, page.selected)
        LazyColumn(Modifier.fillMaxSize(), state = listState) {
            itemsIndexed(EqPresets) { i, p -> ListRow(p.name, "", i == page.selected, height = 48) { onTap(i) } }
        }
    }
}

/** ロックダウン中か（画面の余白の取り方を切り替えるため、Compose から見える形で持つ） */
object LockTaskState {
    val locked = androidx.compose.runtime.mutableStateOf(false)
}

/** ロックダウン（管理役のロックタスク）中か */
private fun inLockTask(c: Context): Boolean =
    c.getSystemService(android.app.ActivityManager::class.java).lockTaskModeState !=
        android.app.ActivityManager.LOCK_TASK_MODE_NONE

/** その曲（ドキュメント）がまだあるか。読めなければ「ない」 */
internal fun docExists(ctx: android.content.Context, uri: android.net.Uri): Boolean = runCatching {
    ctx.contentResolver.query(uri, arrayOf(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)
        ?.use { it.moveToFirst() } ?: false
}.getOrDefault(false)

/** 右上の物理ボタン（nubia S2 の gpio-keys の KEY_FN） */
internal val LOCK_KEYS = setOf(android.view.KeyEvent.KEYCODE_FUNCTION)
internal const val LOCK_KEY_HOLD_MS = 700L
private const val HOURS = 24
private const val MINUTES = 60
private const val MINUTE_STEP = 5
private const val ALARM_FALLBACK_SONGS = 50
private const val HOLD_FIRST_MS = 450L
private const val HOLD_REPEAT_MS = 110L
private const val SETTINGS_TICK_MS = 10_000L

/** なぞって戻るとき: 離してから画面が出ていく・元に戻るまで（ミリ秒） */
private const val SWIPE_OUT_MS = 180

/** 下の再生中の帯の高さの見込み（dp）。測る前に全画面を開いたときに使う */
private const val MINI_DEFAULT_DP = 64

/** 一覧の1行（曲・アルバム・フォルダ・プレイリスト） */
@Composable
private fun BrowseRow(page: BrowsePage, entry: Entry, i: Int, header: Boolean, state: PlayerState?, hearts: RowHearts,
                      onHold: (Entry) -> Unit, onOpen: (Entry) -> Unit) {
    val label = labelOf(page, entry)
    val trailing = trailingOf(page, entry)
    val h = hearts.of(page, entry)
    val sub = (entry as? FolderEntry)?.doc?.id?.let { page.listing.subs[it] }
        ?: (entry as? TrackEntry)?.doc?.id?.let { page.listing.subs[it] }
    // アルバムの画面では、曲の左に曲番号（Apple Music のように）
    val lead = if (header && entry is TrackEntry) TagDb.track(entry.doc.id)?.trackNum?.takeIf { it > 0 }?.toString() ?: "" else null
    // 再生中の曲は左に小さなバー（Apple Music のように。アルバムの画面では曲番号の代わり）
    val current = entry is TrackEntry && entry.doc.id == state?.currentId
    val art = (entry as? FolderEntry)?.doc?.id?.let { page.listing.arts[it] }
    ListRow(label, trailing, i == page.selected, sub = sub, lead = lead, art = art,
        playing = if (current) state?.isPlaying == true else null,
        dim = entry is TrackEntry && entry.doc.id in page.missing,
        heart = h?.let(hearts::shown), onHeart = h?.let { { hearts.tap(it) } },
        onLongClick = if (holdable(entry)) ({ onHold(entry) }) else null) { page.selected = i; onOpen(entry) }
}

/** 一覧が空のときの案内 */
private fun emptyMessage(kind: ListKind): String = when (kind) {
    ListKind.Favorites -> "No favorites yet\n\nHold the center button\non a song or album to add it"
    ListKind.MostPlayed -> "Nothing played yet"
    ListKind.Recent, ListKind.Playlists, ListKind.Day -> "No songs"
    ListKind.Playlist -> "No songs yet\n\nHold the center button\non a song or album\nand choose Add to Playlist"
    ListKind.Folder -> "No songs\n\nPut music in the Music folder\non the microSD card"
}

/** 行の右の文字: よく聴く曲では回数、曲は何もなし、ほかは「›」 */
private fun trailingOf(page: BrowsePage, entry: Entry): String = when (entry) {
    is TrackEntry -> if (page.kind == ListKind.MostPlayed) Favorites.plays(entry.doc.id).toString() else ""
    else -> "›"
}

/**
 * 一覧の行のハート。曲とアルバムの行に出す（よく聴く曲の画面は回数を出すので除く。フォルダには出さない）。
 * 外したあとも、この画面にいる間は ♡ で残して付け直せるようにする（[touched] はこの画面でタップした行）
 */
private class RowHearts(private val book: HeartBook, private val touched: MutableList<String>, private val onHeart: (Heart) -> Unit) {
    fun of(page: BrowsePage, entry: Entry): Heart? = when {
        entry is TrackEntry && page.kind != ListKind.MostPlayed -> book.of(entry.doc)
        entry is FolderEntry -> book.of(entry.doc)
        else -> null
    }

    /** true = ♥、false = ♡、null = 出さない */
    fun shown(heart: Heart): Boolean? = if (heart.isOn) true else if (heart.id in touched) false else null

    fun tap(heart: Heart) {
        touched += heart.id
        onHeart(heart)
    }
}

/** 一覧の行のハートの、指で押せる広さ（dp） */
private const val HEART_TOUCH_DP = 44
private const val SWIPE_BACK_MS = 220

/** なぞって戻るとき、下の画面がどれだけ左から出てくるか（幅に対して）と、最初の暗さ */
private const val SWIPE_PARALLAX = 0.3f
private const val SWIPE_DIM = 0.25f
private const val WAKE_MS = 10_000L
private const val ALARM_MUSIC_HINT = "Hold a song, album or playlist\nand choose Use for Alarm"
internal const val LOCKED_NOTICE = "🔒 Locked · hold the top side button to unlock"
internal const val SCREEN_TICK_MS = 5_000L
/** 曲を読み込んでから、全部のアルバムの絵を作り始めるまで */
private const val WARM_AFTER_MS = 3_000L
/** 曲が変わってから、次と前の曲を先に読み始めるまで */
private const val PREFETCH_AFTER_MS = 800L
