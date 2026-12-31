package io.github.stephenjoy98.toolkit.picker

import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Log
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Debug builds only: stands in for another app that asks for a picture, so the smoke test can go through the picture picker
 * end to end. Asks with ACTION_GET_CONTENT image/\* (aimed at Toolkit, as the shell can't tap a chooser reliably), passes
 * on `debug_picture` and any aspectX/aspectY/outputX/outputY extras, then shows and logs what came back.
 */
class DebugPickCaller : Activity() {
    private lateinit var text: TextView
    private lateinit var image: ImageView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        text = TextView(this).apply { textSize = 18f; setPadding(48, 160, 48, 24); text = "Asking Toolkit for a picture…" }
        image = ImageView(this).apply { adjustViewBounds = true; setPadding(48, 0, 48, 0) }
        setContentView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(text); addView(image) })
        if (savedInstanceState != null) return
        val ask = Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE).setPackage(packageName)
        intent.extras?.let { ask.putExtras(it) }
        startActivityForResult(ask, 1)
    }

    @Deprecated("Simplest for a debug-only stand-in")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) {
            Log.i(TAG, "result: cancelled"); text.text = "Cancelled: no picture came back"; return
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes().size } ?: 0
        val line = "result: $uri ${bounds.outWidth}x${bounds.outHeight} ${bounds.outMimeType} $bytes bytes"
        Log.i(TAG, line); text.text = "Got a picture back\n${bounds.outWidth} × ${bounds.outHeight}, ${bytes / 1024} KB"
        contentResolver.openInputStream(uri)?.use { image.setImageBitmap(BitmapFactory.decodeStream(it)) }
    }

    companion object { const val TAG = "DebugPickCaller" }
}
