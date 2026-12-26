// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.gif

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.ext.SdkExtensions
import android.provider.MediaStore
import android.widget.Toast
import helium314.keyboard.latin.R

/**
 * Frost: opens the system photo picker for GIFs and copies the picked files into [GifStore].
 * The picker gives access only to the files the owner picks, so no media permission is needed.
 * Has no window of its own; it closes when the copy is done.
 */
class GifPickerActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return // the picker is already open
        try {
            @Suppress("DEPRECATION") // no AndroidX activity here; the plain call works on every version
            startActivityForResult(pickIntent(), REQUEST)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.gif_picker_missing, Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun pickIntent(): Intent =
        if (hasPhotoPicker()) Intent(MediaStore.ACTION_PICK_IMAGES)
            .setType(GifStore.MIME)
            .putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, MAX_PICK)
        else Intent(Intent.ACTION_GET_CONTENT)
            .setType(GifStore.MIME)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)

    private fun hasPhotoPicker() = Build.VERSION.SDK_INT >= 33 ||
        (Build.VERSION.SDK_INT >= 30 && SdkExtensions.getExtensionVersion(Build.VERSION_CODES.R) >= 2)

    @Deprecated("plain Activity API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST || resultCode != RESULT_OK || data == null) {
            finish()
            return
        }
        val uris = mutableListOf<Uri>()
        data.clipData?.let { clip -> for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let { uris.add(it) } }
        if (uris.isEmpty()) data.data?.let { uris.add(it) }
        val app = applicationContext
        Thread {
            val failed = uris.count { uri ->
                val result = try {
                    contentResolver.openInputStream(uri)?.let { GifStore.add(app, it) } ?: GifStore.Result.FAILED
                } catch (e: Exception) {
                    GifStore.Result.FAILED
                }
                result != GifStore.Result.ADDED
            }
            runOnUiThread {
                if (failed > 0) Toast.makeText(app, R.string.gif_add_failed, Toast.LENGTH_LONG).show()
                finish()
            }
        }.start()
    }

    companion object {
        private const val REQUEST = 1
        private const val MAX_PICK = 20
    }
}
