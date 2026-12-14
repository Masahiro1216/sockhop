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

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * 画面のいちばん上の行（前面カメラの穴がある行）。ロックダウン中は端末の時計や電池の表示が出ないので、
 * 行ごと黒くして、左に時刻、右に電池の残りを自分で出す。カメラの穴は真ん中なので、両端に寄せる。
 * ロックダウンでないときは端末の表示が出るので、何もしない。
 */
object StatusStrip {
    /** 電池の残り（%）。分からなければ null */
    fun percent(level: Int, scale: Int): Int? =
        if (level < 0 || scale <= 0) null else (level * 100 / scale).coerceIn(0, 100)

    /** 残りが少ない（赤で出す）。充電中は赤にしない */
    fun low(percent: Int, charging: Boolean): Boolean = !charging && percent <= LOW

    private const val LOW = 15

    @Composable
    fun Bar() {
        if (!LockTaskState.locked.value) return
        Row(
            Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                .background(Color.Black).padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Clock()
            Battery()
        }
    }
}

private val TEXT = Color(0xFFF4F5F7)

@Composable
private fun Clock() {
    val c = LocalContext.current
    var now by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            val pattern = if (android.text.format.DateFormat.is24HourFormat(c)) "H:mm" else "h:mm"
            now = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern(pattern))
            delay(60_000L - System.currentTimeMillis() % 60_000L + 50L) // 分が変わったら
        }
    }
    Text(now, color = TEXT, fontSize = 14.sp)
}

@Composable
private fun Battery() {
    val c = LocalContext.current
    var percent by remember { mutableStateOf<Int?>(null) }
    var charging by remember { mutableStateOf(false) }
    DisposableEffect(c) {
        fun read(i: Intent?) {
            if (i == null) return
            percent = StatusStrip.percent(i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), i.getIntExtra(BatteryManager.EXTRA_SCALE, -1))
            val s = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            charging = s == BatteryManager.BATTERY_STATUS_CHARGING || s == BatteryManager.BATTERY_STATUS_FULL
        }
        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) = read(i)
        }
        // 電池の知らせは端末が配るもので、登録するとすぐ今の値も届く
        read(androidx.core.content.ContextCompat.registerReceiver(c, r, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED))
        onDispose { c.unregisterReceiver(r) }
    }
    val p = percent ?: return
    val color = if (StatusStrip.low(p, charging)) Color(0xFFFF5A4F) else TEXT
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$p%", color = color, fontSize = 14.sp)
        Spacer(Modifier.width(6.dp))
        Box(Modifier.size(width = 26.dp, height = 13.dp)) { BatteryIcon(p, charging, color) }
    }
}

/** 電池の絵: 枠と先っぽ、残りの分だけ塗る。充電中は稲妻 */
@Composable
private fun BatteryIcon(percent: Int, charging: Boolean, color: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val tip = size.width * 0.08f
        val body = Size(size.width - tip - 1.dp.toPx(), size.height)
        val stroke = 1.2.dp.toPx()
        val r = CornerRadius(3.dp.toPx())
        drawRoundRect(color, Offset.Zero, body, r, style = Stroke(stroke))
        drawRoundRect(color, Offset(body.width + 1.dp.toPx(), size.height * 0.3f), Size(tip, size.height * 0.4f), CornerRadius(1.dp.toPx()))
        val pad = stroke + 1.dp.toPx()
        val fill = (body.width - pad * 2) * percent / 100f
        drawRoundRect(if (charging) Color(0xFF5BD46A) else color, Offset(pad, pad), Size(fill, body.height - pad * 2), CornerRadius(1.5.dp.toPx()))
        if (charging) {
            val w = body.width
            val h = body.height
            val bolt = Path().apply {
                moveTo(w * 0.56f, h * 0.08f); lineTo(w * 0.34f, h * 0.56f); lineTo(w * 0.5f, h * 0.56f)
                lineTo(w * 0.44f, h * 0.92f); lineTo(w * 0.68f, h * 0.42f); lineTo(w * 0.52f, h * 0.42f); close()
            }
            drawPath(bolt, Color.Black)
        }
    }
}
