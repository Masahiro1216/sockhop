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

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.util.Log
import llm.slop.sockhop.ui.db.TagDb
import org.json.JSONObject
import java.io.File

/**
 * 管理役（wheelplayer-admin）とのやりとり（依頼書 2.8）。
 * - 正常の知らせ: 再生の準備ができたら、管理役に明示的ブロードキャストを送る。
 *   更新のあと10分以内にこれが来ないと、管理役がロールバックする。
 * - 設定の退避と復元: 管理役だけが呼べる ContentProvider（SettingsBackupProvider）。
 */
object AdminLink {
    const val ADMIN_PACKAGE = "io.github.masahiro1216.wheeladmin"
    const val ACTION_READY = "io.github.masahiro1216.wheeladmin.action.PLAYER_READY"
    const val ACTION_FOLDER_DONE = "io.github.masahiro1216.wheeladmin.action.FOLDER_DONE"
    const val ACTION_SLEEP = "io.github.masahiro1216.wheeladmin.action.SLEEP"
    private var sent = false

    /**
     * 管理役に、すぐ画面を消してもらう（ポケットの中で覆われたまま時間がたったとき）。
     * 送り主が分かるようにして送る（管理役はプレーヤーからの頼みだけ受ける）
     */
    fun sleep(c: Context) {
        val i = Intent(ACTION_SLEEP).setPackage(ADMIN_PACKAGE)
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                c.sendBroadcast(i, null, android.app.BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle())
            } else {
                c.sendBroadcast(i)
            }
        }.onFailure { EventLog.log("pocket", "sleep request failed: ${it.javaClass.simpleName}") }
    }

    /** 音楽フォルダを選び終わった（選ばずに戻った場合も） */
    fun folderDone(c: Context, ok: Boolean) {
        runCatching {
            c.sendBroadcast(Intent(ACTION_FOLDER_DONE).setPackage(ADMIN_PACKAGE).putExtra("ok", ok))
        }
    }

    /** プロセスごとに1回だけ送る */
    fun ready(c: Context) {
        if (sent || !llm.slop.sockhop.BuildConfig.WHEEL_SEND_READY) return
        sent = true
        EventLog.log("admin", "ready sent")
        val vc = runCatching {
            c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode
        }.getOrDefault(-1L)
        runCatching {
            c.sendBroadcast(Intent(ACTION_READY).setPackage(ADMIN_PACKAGE).putExtra("versionCode", vc))
        }.onFailure { Log.w("WheelPlayer", "ready broadcast failed", it) }
    }
}

/**
 * 設定を JSON で渡す・受け取る。管理役のパッケージからしか呼べない。
 * 中身: wheel の SharedPreferences（テーマ、EQ、クリック音、振動）と、Rockbox の config.cfg。
 * 音楽フォルダ（SAF）の許可は入れない。アンインストールで消える許可は、戻しても使えないため。
 */
class SettingsBackupProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val c = context ?: return null
        val caller = callingPackage
        val uidOk = c.packageManager.getPackagesForUid(Binder.getCallingUid())?.contains(AdminLink.ADMIN_PACKAGE) == true
        if (caller != AdminLink.ADMIN_PACKAGE || !uidOk) throw SecurityException("admin only")
        EventLog.init(c, "player process (asked by the admin)") // 画面より先に呼ばれることがある
        return when (method) {
            "export" -> Bundle().apply { putString("json", export(c).toString()) }
            "import" -> { import(c, JSONObject(arg ?: "{}")); reload(c); EventLog.log("admin", "settings imported"); Bundle() }
            // 記録: arg（前回の最後の行の時刻）より後を返す。管理役が更新の Worker に送る
            "log" -> Bundle().apply { putString("text", EventLog.since(arg)) }
            // ハート・聴いた回数・Play History を消す（本体とカードの控えの両方。曲・設定・プレイリストは残す）
            "resetPlayData" -> { resetPlayData(c); Bundle() }
            else -> null
        }
    }

    private fun resetPlayData(c: Context) {
        TagDb.load(c) // 立ち上がったばかりで、まだ読んでいなければ読む（読み終わりを待ってから消す）
        val until = android.os.SystemClock.elapsedRealtime() + LOAD_WAIT_MS
        while (!TagDb.loaded && android.os.SystemClock.elapsedRealtime() < until) Thread.sleep(LOAD_STEP_MS)
        check(TagDb.loaded) { "database not loaded" }
        StatsCard.reset(c)
        PlayDiary.reset(c)
        EventLog.log("admin", "play data reset (hearts, play counts, Play History)")
    }

    private fun cfg(c: Context) = File(c.filesDir, "config.cfg")

    private fun export(c: Context): JSONObject {
        val prefs = JSONObject()
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all.forEach { (k, v) ->
            when (v) {
                is Int -> prefs.put(k, JSONObject().put("i", v))
                is Boolean -> prefs.put(k, JSONObject().put("b", v))
                is String -> prefs.put(k, JSONObject().put("s", v))
                is Long -> prefs.put(k, JSONObject().put("l", v))
                is Float -> prefs.put(k, JSONObject().put("f", v.toDouble()))
            }
        }
        return JSONObject().put("prefs", prefs).put("cfg", cfg(c).takeIf { it.isFile }?.readText())
    }

    /** 戻した設定を、動いているプレーヤーにすぐ効かせる（管理役が、画面が点いてから戻すことがあるため） */
    private fun reload(c: Context) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            ThemeStore.load(c)
            FeedbackSettings.load(c)
            Guard.load(c)
            EqState.load(c)
            EqState.apply(llm.slop.sockhop.SettingsStore.get(c), EqPresets[EqState.index.intValue])
        }
    }

    private fun import(c: Context, j: JSONObject) {
        val e = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        j.optJSONObject("prefs")?.let { p ->
            p.keys().forEach { k ->
                val o = p.getJSONObject(k)
                when {
                    o.has("i") -> e.putInt(k, o.getInt("i"))
                    o.has("b") -> e.putBoolean(k, o.getBoolean("b"))
                    o.has("s") -> e.putString(k, o.getString("s"))
                    o.has("l") -> e.putLong(k, o.getLong("l"))
                    o.has("f") -> e.putFloat(k, o.getDouble("f").toFloat())
                }
            }
        }
        // 管理役に返す前に書き終える（管理役はこのあとプレーヤーを止めたり入れ替えたりするので、apply だと書き込む前に終わることがある）
        val saved = e.commit()
        if (!saved) android.util.Log.w("WheelPlayer", "settings import: commit failed")
        j.optString("cfg", "").takeIf { it.isNotEmpty() }?.let { cfg(c).writeText(it) }
    }

    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}

private const val LOAD_WAIT_MS = 10_000L
private const val LOAD_STEP_MS = 100L
