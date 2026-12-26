// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.gif

import android.annotation.SuppressLint
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.util.LruCache
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.KeyboardActionListener
import helium314.keyboard.keyboard.KeyboardElement
import helium314.keyboard.keyboard.KeyboardLayoutSet
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.KeyboardTypeface
import helium314.keyboard.keyboard.MainKeyboardView
import helium314.keyboard.keyboard.PointerTracker
import helium314.keyboard.keyboard.clipboard.ClipboardLayoutParams
import helium314.keyboard.keyboard.internal.KeyDrawParams
import helium314.keyboard.keyboard.internal.KeyVisualAttributes
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.ResourceUtils
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/**
 * Frost: the GIF panel. A grid of the GIFs in [GifStore], with an "Add GIFs" tile first.
 * Tap a GIF to send it to the app; hold one to show remove buttons.
 * Thumbnails are the first frame, decoded off the main thread, so the panel stays light.
 */
@SuppressLint("CustomViewStyleable", "NotifyDataSetChanged")
class GifPanelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet?,
    defStyle: Int = R.attr.clipboardHistoryViewStyle
) : LinearLayout(context, attrs, defStyle) {

    private val keyBackgroundId: Int
    private lateinit var list: RecyclerView
    private lateinit var emptyView: TextView
    private lateinit var listener: KeyboardActionListener
    private var editorInfo: EditorInfo? = null
    private var files: List<File> = emptyList()
    private var editing = false
    private var textColor = Color.GRAY
    private var textSize = 0f
    private var typeface: Typeface? = null
    private val adapter = Adapter()
    private val main = Handler(Looper.getMainLooper())
    private val loader = Executors.newSingleThreadExecutor()
    private val thumbs = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    init {
        @SuppressLint("UseKtx")
        val keyboardViewAttr = context.obtainStyledAttributes(attrs, R.styleable.KeyboardView, defStyle, R.style.KeyboardView)
        keyBackgroundId = keyboardViewAttr.getResourceId(R.styleable.KeyboardView_keyBackground, 0)
        keyboardViewAttr.recycle()
        fitsSystemWindows = true
    }

    override fun onFinishInflate() {
        super.onFinishInflate()
        emptyView = findViewById(R.id.gif_empty_view)
        list = findViewById<RecyclerView>(R.id.gif_list).apply {
            layoutManager = GridLayoutManager(context, COLUMNS)
            adapter = this@GifPanelView.adapter
            itemAnimator = null
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        // same size as the clipboard panel
        val width = ResourceUtils.getKeyboardWidth(context, Settings.getValues()) + paddingLeft + paddingRight
        val height = ResourceUtils.getSecondaryKeyboardHeight(resources, Settings.getValues()) + stripSpace() + paddingTop + paddingBottom
        setMeasuredDimension(width, height)
    }

    /** The strip above the panel is hidden for GIFs; the panel takes its place so the keyboard keeps its height. */
    private fun stripSpace() =
        if (Settings.getValues().isSecondaryStripVisible) resources.getDimensionPixelSize(R.dimen.config_suggestions_strip_height) else 0

    fun setHardwareAcceleratedDrawingEnabled(enabled: Boolean) {
        if (enabled) setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun startGifPanel(keyVisualAttr: KeyVisualAttributes?, editorInfo: EditorInfo, listener: KeyboardActionListener) {
        this.listener = listener
        this.editorInfo = editorInfo
        editing = false
        val layoutParams = ClipboardLayoutParams(context)
        val params = KeyDrawParams()
        params.updateParams(layoutParams.bottomRowKeyboardHeight, keyVisualAttr)
        KeyboardTypeface.customTypeface()?.let { params.mTypeface = it }
        textColor = params.mTextColor
        textSize = params.mLabelSize.toFloat()
        typeface = params.mTypeface

        val keyboardView = findViewById<MainKeyboardView>(R.id.bottom_row_keyboard)
        keyboardView.setKeyboardActionListener(listener)
        PointerTracker.switchTo(keyboardView)
        val kls = KeyboardLayoutSet.Builder.buildEmojiClipBottomRow(context, editorInfo)
        keyboardView.setKeyboard(kls.getKeyboard(KeyboardElement.CLIPBOARD_BOTTOM_ROW))

        layoutParams.setListProperties(list)
        list.layoutParams.height += stripSpace()
        val settings = Settings.getValues()
        val keyboardWidth = ResourceUtils.getKeyboardWidth(context, settings)
        list.layoutParams.width = keyboardWidth
        val keyboardAttr = context.obtainStyledAttributes(null, R.styleable.Keyboard, R.attr.keyboardStyle, R.style.Keyboard)
        val left = (keyboardAttr.getFraction(R.styleable.Keyboard_keyboardLeftPadding, keyboardWidth, keyboardWidth, 0f) * settings.mSidePaddingScale).toInt()
        val right = (keyboardAttr.getFraction(R.styleable.Keyboard_keyboardRightPadding, keyboardWidth, keyboardWidth, 0f) * settings.mSidePaddingScale).toInt()
        keyboardAttr.recycle()
        list.setPadding(left, list.paddingTop, right, list.paddingBottom)

        emptyView.apply {
            KeyboardTypeface.applyToTextView(this)
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, textSize)
        }
        reload()
    }

    fun stopGifPanel() {
        editing = false
        thumbs.evictAll()
    }

    /** Called when the panel is shown again, for example after the picker added GIFs. */
    fun reload() {
        files = GifStore.list(context)
        emptyView.visibility = if (files.isEmpty()) VISIBLE else GONE
        adapter.notifyDataSetChanged()
    }

    private fun openPicker() {
        GifStore.expectReturn(editorInfo?.packageName, SystemClock.uptimeMillis())
        val intent = Intent(context, GifPickerActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        context.startActivity(intent)
    }

    private fun send(file: File) {
        val accepted = editorInfo?.let { EditorInfoCompat.getContentMimeTypes(it) }.orEmpty()
        if (accepted.isNotEmpty() && accepted.none { ClipDescription.compareMimeTypes(GifStore.MIME, it) }) {
            KeyboardSwitcher.getInstance().showToast(context.getString(R.string.gif_not_accepted), true)
            return
        }
        listener.onPressKey(KeyCode.NOT_SPECIFIED, 0, 1, HapticEvent.KEY_PRESS)
        val info = InputContentInfoCompat(GifStore.uri(context, file), ClipDescription("GIF", arrayOf(GifStore.MIME)), null)
        listener.onContent(info)
        listener.onReleaseKey(KeyCode.NOT_SPECIFIED, false)
        GifStore.markUsed(file) // the list is reordered the next time the panel opens, not under the finger
    }

    private fun setEditing(on: Boolean) {
        editing = on
        adapter.notifyDataSetChanged()
    }

    private fun thumbnail(file: File, tile: Tile) {
        val key = file.path + ":" + file.length()
        thumbs.get(key)?.let { tile.image.setImageBitmap(it); return }
        tile.image.setImageDrawable(null)
        val target = max(1, resources.displayMetrics.widthPixels / COLUMNS)
        loader.execute {
            val bitmap = decodeFirstFrame(file, target)
            main.post {
                if (bitmap != null) thumbs.put(key, bitmap)
                if (tile.tag == file) tile.image.setImageBitmap(bitmap)
            }
        }
    }

    private inner class Tile(context: Context) : FrameLayout(context) {
        val image = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        val label = TextView(context).apply { gravity = Gravity.CENTER }
        val badge = TextView(context).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.rgb(0xE5, 0x3E, 0x3E)) }
            contentDescription = context.getString(R.string.gif_remove)
        }

        init {
            setBackgroundResource(keyBackgroundId)
            Settings.getValues().mColors.setBackground(this, ColorType.KEY_BACKGROUND)
            outlineProvider = ViewOutlineProvider.BACKGROUND
            clipToOutline = true
            isHapticFeedbackEnabled = false
            addView(image, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            addView(label, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            val size = (resources.displayMetrics.density * 24).toInt()
            val margin = (resources.displayMetrics.density * 4).toInt()
            addView(badge, FrameLayout.LayoutParams(size, size, Gravity.TOP or Gravity.END).apply { setMargins(margin, margin, margin, margin) })
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            super.onMeasure(widthMeasureSpec, widthMeasureSpec) // square
        }
    }

    private inner class Holder(val tile: Tile) : RecyclerView.ViewHolder(tile)

    private inner class Adapter : RecyclerView.Adapter<Holder>() {
        override fun getItemCount() = files.size + 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val tile = Tile(parent.context)
            tile.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            ClipboardLayoutParams(parent.context).setItemProperties(tile)
            return Holder(tile)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val tile = holder.tile
            tile.label.apply {
                typeface = this@GifPanelView.typeface
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, textSize)
            }
            if (position == 0) {
                tile.tag = null
                tile.image.setImageDrawable(null)
                tile.label.visibility = VISIBLE
                tile.label.text = context.getString(if (editing) R.string.gif_done else R.string.gif_add)
                tile.badge.visibility = GONE
                tile.contentDescription = tile.label.text
                tile.setOnClickListener { if (editing) setEditing(false) else openPicker() }
                tile.setOnLongClickListener(null)
                return
            }
            val file = files[position - 1]
            tile.tag = file
            tile.label.visibility = GONE
            tile.badge.visibility = if (editing) VISIBLE else GONE
            tile.contentDescription = "GIF"
            thumbnail(file, tile)
            tile.setOnClickListener {
                if (editing) {
                    GifStore.remove(file)
                    reload()
                } else send(file)
            }
            tile.setOnLongClickListener { setEditing(!editing); true }
        }
    }

    companion object {
        private const val COLUMNS = 4

        /** The first frame, scaled down by a power of two to about [target] pixels. */
        fun decodeFirstFrame(file: File, target: Int): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (min(bounds.outWidth, bounds.outHeight) / (sample * 2) >= target) sample *= 2
            return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }
}
