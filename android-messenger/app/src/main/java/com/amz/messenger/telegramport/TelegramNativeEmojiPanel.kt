package com.amz.messenger.telegramport

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.icu.lang.UCharacter
import android.icu.lang.UProperty
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.telegram.messenger.AndroidUtilities

/**
 * Native emoji/sticker/GIF panel modelled on Telegram Android's EmojiView.
 * The original Telegram EmojiView relies on Telegram asset packs, media
 * controllers and account-specific sticker APIs; this native panel uses the
 * Unicode emoji set and sends media through Rozhinagram's existing Supabase
 * repository/Storage path instead.
 */
@Composable
fun TelegramNativeEmojiPanel(
    initialTab: Int = 0,
    onEmoji: (String) -> Unit,
    onSticker: (String) -> Unit,
    onGif: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val emojiCallback = rememberUpdatedState(onEmoji)
    val stickerCallback = rememberUpdatedState(onSticker)
    val gifCallback = rememberUpdatedState(onGif)
    val dismissCallback = rememberUpdatedState(onDismiss)
    AndroidView(
        modifier = modifier,
        factory = { context ->
            NativeTelegramEmojiPanel(context, initialTab).apply {
                bind(
                    onEmoji = { emojiCallback.value(it) },
                    onSticker = { stickerCallback.value(it) },
                    onGif = { gifCallback.value() },
                    onDismiss = { dismissCallback.value() }
                )
            }
        },
        update = { panel ->
            panel.bind(
                onEmoji = { emojiCallback.value(it) },
                onSticker = { stickerCallback.value(it) },
                onGif = { gifCallback.value() },
                onDismiss = { dismissCallback.value() }
            )
        }
    )
}

private class NativeTelegramEmojiPanel(context: Context, initialTab: Int) : LinearLayout(context) {
    private val prefs = context.getSharedPreferences("rozhinagram_emoji", Context.MODE_PRIVATE)
    private val header = TextView(context)
    private val tabStrip = LinearLayout(context)
    private val categoryScroll = HorizontalScrollView(context)
    private val categoryStrip = LinearLayout(context)
    private val recentScroll = HorizontalScrollView(context)
    private val recentStrip = LinearLayout(context)
    private val grid = RecyclerView(context)
    private val gifAction = TextView(context)
    private val adapter = EmojiGridAdapter { value ->
        when (activeTab) {
            TAB_EMOJI -> chooseEmoji(value)
            TAB_STICKER -> callbacks.onSticker(value)
            else -> Unit
        }
    }
    private val tabs = listOf("ایموجی", "استیکر", "GIF")
    private val categories = listOf("😀", "🐻", "🍎", "⚽", "🚗", "💡", "❤️", "🏳️")
    private val allEmojis = buildEmojiList()
    private val categorized = buildCategories(allEmojis)
    private val stickerPacks = linkedMapOf(
        "احساسات" to listOf("😀", "😂", "🥰", "😍", "😎", "🤔", "😭", "😡", "🥳", "😴", "🤗", "😇"),
        "واکنش‌ها" to listOf("👍", "👎", "👏", "🙏", "🤝", "💪", "👌", "✌️", "🫶", "❤️", "💔", "💯"),
        "مناسبت‌ها" to listOf("🎉", "🎂", "🎁", "🎄", "🎃", "💐", "🌹", "🔥", "⭐", "🏆", "🎈", "🍀")
    )
    private var activeTab = initialTab.coerceIn(TAB_EMOJI, TAB_GIF)
    private var activeCategory = 0
    private var activeStickerPack = 0
    private var callbacks = Callbacks()

    private data class Callbacks(
        val onEmoji: (String) -> Unit = {},
        val onSticker: (String) -> Unit = {},
        val onGif: () -> Unit = {},
        val onDismiss: () -> Unit = {}
    )

    init {
        orientation = VERTICAL
        setPadding(dp(7), dp(4), dp(7), dp(8))
        background = rounded(if (isDark()) 0xFF202B36.toInt() else 0xFFF4F6F8.toInt(), 14)

        val headerRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.apply {
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(primaryText())
            text = "ایموجی‌ها"
            setPadding(dp(9), 0, 0, 0)
        }
        headerRow.addView(header, LayoutParams(0, dp(38), 1f))
        headerRow.addView(actionText("×", 26f) { callbacks.onDismiss() }, LayoutParams(dp(40), dp(38)))
        addView(headerRow)

        tabStrip.orientation = HORIZONTAL
        tabStrip.gravity = Gravity.CENTER
        addView(tabStrip, LayoutParams(LayoutParams.MATCH_PARENT, dp(42)))

        categoryScroll.isHorizontalScrollBarEnabled = false
        categoryScroll.addView(categoryStrip)
        categoryStrip.orientation = HORIZONTAL
        categoryStrip.gravity = Gravity.CENTER_VERTICAL
        addView(categoryScroll, LayoutParams(LayoutParams.MATCH_PARENT, dp(40)))

        recentScroll.isHorizontalScrollBarEnabled = false
        recentScroll.addView(recentStrip)
        recentStrip.orientation = HORIZONTAL
        recentStrip.gravity = Gravity.CENTER_VERTICAL
        addView(recentScroll, LayoutParams(LayoutParams.MATCH_PARENT, dp(42)))

        grid.layoutManager = GridLayoutManager(context, spanCount())
        grid.adapter = adapter
        grid.overScrollMode = View.OVER_SCROLL_NEVER
        grid.itemAnimator = null
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, dp(185)))
        gifAction.apply {
            text = "انتخاب GIF از دستگاه"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(accent())
            background = rounded(accent().let { blend(it, Color.WHITE, .86f) }, 10)
            isClickable = true
            isFocusable = true
            setOnClickListener { callbacks.onGif() }
            visibility = GONE
        }
        addView(gifAction, LayoutParams(LayoutParams.MATCH_PARENT, dp(72)))

        renderTabs()
        renderCategories()
        renderRecent()
        renderGrid()
    }

    fun bind(onEmoji: (String) -> Unit, onSticker: (String) -> Unit, onGif: () -> Unit, onDismiss: () -> Unit) {
        callbacks = Callbacks(onEmoji, onSticker, onGif, onDismiss)
    }

    private fun renderTabs() {
        tabStrip.removeAllViews()
        tabs.forEachIndexed { index, label ->
            val tab = actionText(label, 12f) {
                activeTab = index
                renderTabs()
                renderCategories()
                renderRecent()
                renderGrid()
            }
            tab.setTextColor(if (activeTab == index) accent() else secondaryText())
            tab.background = rounded(
                if (activeTab == index) accent().let { blend(it, Color.WHITE, if (isDark()) .78f else .88f) }
                else Color.TRANSPARENT, 9
            )
            tabStrip.addView(tab, LayoutParams(0, dp(34), 1f).apply {
                marginStart = dp(3); marginEnd = dp(3)
            })
        }
        header.text = when (activeTab) {
            TAB_EMOJI -> "ایموجی‌ها"
            TAB_STICKER -> "استیکرها"
            else -> "GIF"
        }
    }

    private fun renderCategories() {
        categoryStrip.removeAllViews()
        when (activeTab) {
            TAB_EMOJI -> categories.forEachIndexed { index, emoji ->
                val item = actionText(emoji, 22f) {
                    activeCategory = index
                    renderCategories()
                    renderGrid()
                }
                item.background = rounded(if (activeCategory == index) accent().let { blend(it, Color.WHITE, .82f) } else Color.TRANSPARENT, 20)
                categoryStrip.addView(item, LayoutParams(dp(40), dp(38)))
            }
            TAB_STICKER -> stickerPacks.keys.forEachIndexed { index, label ->
                val item = actionText(label, 11f) {
                    activeStickerPack = index
                    renderCategories()
                    renderGrid()
                }
                item.setTextColor(if (activeStickerPack == index) accent() else secondaryText())
                item.background = rounded(if (activeStickerPack == index) accent().let { blend(it, Color.WHITE, .82f) } else Color.TRANSPARENT, 8)
                categoryStrip.addView(item, LayoutParams(LayoutParams.WRAP_CONTENT, dp(34)).apply {
                    marginEnd = dp(6)
                })
            }
            else -> Unit
        }
        categoryScroll.visibility = if (activeTab == TAB_GIF) GONE else VISIBLE
    }

    private fun renderRecent() {
        recentStrip.removeAllViews()
        val recent = prefs.getString("recent", "").orEmpty()
            .split("\u001F").filter { it.isNotBlank() }.take(24)
        recent.forEach { emoji ->
            recentStrip.addView(actionText(emoji, 22f) { chooseEmoji(emoji) },
                LayoutParams(dp(38), dp(40)))
        }
        recentScroll.visibility = if (activeTab == TAB_EMOJI && recent.isNotEmpty()) VISIBLE else GONE
    }

    private fun renderGrid() {
        when (activeTab) {
            TAB_EMOJI -> {
                grid.visibility = VISIBLE
                adapter.submit(categorized.getOrNull(activeCategory)?.second ?: allEmojis)
            }
            TAB_STICKER -> {
                grid.visibility = VISIBLE
                adapter.submit(stickerPacks.values.elementAtOrNull(activeStickerPack).orEmpty())
            }
            TAB_GIF -> {
                grid.visibility = GONE
            }
        }
        updateGifActionVisibility()
    }

    private fun updateGifActionVisibility() {
        gifAction.visibility = if (activeTab == TAB_GIF) VISIBLE else GONE
    }

    private fun chooseEmoji(value: String) {
        val recent = prefs.getString("recent", "").orEmpty().split("\u001F").filter { it.isNotBlank() }
        val next = (listOf(value) + recent.filterNot { it == value }).take(24)
        prefs.edit().putString("recent", next.joinToString("\u001F")).apply()
        renderRecent()
        callbacks.onEmoji(value)
    }

    private fun actionText(label: String, size: Float, click: () -> Unit) = TextView(context).apply {
        text = label
        textSize = size
        gravity = Gravity.CENTER
        setTextColor(primaryText())
        isClickable = true
        isFocusable = true
        setOnClickListener { click() }
    }

    private fun dp(value: Int) = AndroidUtilities.dp(value)
    private fun spanCount() = (resources.displayMetrics.widthPixels / dp(42)).coerceIn(6, 9)
    private fun isDark() = context.getSharedPreferences("amz_ui_preferences", Context.MODE_PRIVATE)
        .getBoolean("dark_theme", true)
    private fun primaryText() = if (isDark()) Color.WHITE else 0xFF202124.toInt()
    private fun secondaryText() = if (isDark()) 0xFF9BAAB8.toInt() else 0xFF737A80.toInt()
    private fun accent() = 0xFF3390EC.toInt()
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(radius).toFloat()
        setColor(color)
    }

    companion object {
        private const val TAB_EMOJI = 0
        private const val TAB_STICKER = 1
        private const val TAB_GIF = 2

        private fun buildEmojiList(): List<String> {
            val result = mutableListOf<String>()
            val ranges = listOf(0x2300..0x2BFF, 0x1F000..0x1FAFF)
            ranges.forEach { range ->
                range.forEach { cp ->
                    if (UCharacter.hasBinaryProperty(cp, UProperty.EMOJI) &&
                        !UCharacter.hasBinaryProperty(cp, UProperty.EMOJI_COMPONENT) &&
                        !UCharacter.hasBinaryProperty(cp, UProperty.EMOJI_MODIFIER)
                    ) {
                        val base = String(Character.toChars(cp))
                        result += if (UCharacter.hasBinaryProperty(cp, UProperty.EMOJI_PRESENTATION)) base else base + "\uFE0F"
                    }
                }
            }
            val flags = listOf("US", "GB", "IR", "TR", "DE", "FR", "JP", "KR", "IN", "BR", "IT", "ES", "CA", "AU")
            flags.forEach { code ->
                result += code.map { char -> String(Character.toChars(0x1F1E6 + (char - 'A'))) }.joinToString("")
            }
            result += listOf(
                "👨‍👩‍👧‍👦", "👩‍👩‍👧‍👦", "👨‍👨‍👦", "👩‍❤️‍👨", "👩‍❤️‍💋‍👨",
                "🏳️‍🌈", "🏳️‍⚧️", "🏴‍☠️", "❤️‍🔥", "❤️‍🩹"
            )
            return result.distinct()
        }

        private fun buildCategories(emojis: List<String>): List<Pair<String, List<String>>> {
            fun filter(ranges: List<IntRange>) = emojis.filter { emoji -> ranges.any { emoji.codePointAt(0) in it } }
            val base = listOf(
                "😀" to filter(listOf(0x1F466..0x1F487, 0x1F600..0x1F64F, 0x1F910..0x1F97A, 0x1F9B0..0x1F9E6)),
                "🐻" to filter(listOf(0x1F400..0x1F43F, 0x1F980..0x1F9AE)),
                "🍎" to filter(listOf(0x1F345..0x1F37F, 0x1F950..0x1F96F)),
                "⚽" to filter(listOf(0x1F3A0..0x1F3FF, 0x1F93C..0x1F945)),
                "🚗" to filter(listOf(0x1F680..0x1F6FF)),
                "💡" to filter(listOf(0x1F4A0..0x1F4FF, 0x1F5A4..0x1F5FF)),
                "❤️" to filter(listOf(0x2600..0x27BF, 0x1F300..0x1F32F, 0x1F500..0x1F5FF, 0x1F700..0x1F77F)),
                "🏳️" to filter(listOf(0x1F1E6..0x1F1FF, 0x1F3F4..0x1F3F4))
            )
            val covered = base.flatMap { it.second }.toSet()
            return base.mapIndexed { index, (label, items) ->
                label to if (index == 6) (items + emojis.filterNot { it in covered }).distinct() else items.ifEmpty { emojis }
            }
        }

        private fun blend(foreground: Int, background: Int, amount: Float): Int {
            val inverse = 1f - amount
            val red = (Color.red(foreground) * inverse + Color.red(background) * amount).toInt()
            val green = (Color.green(foreground) * inverse + Color.green(background) * amount).toInt()
            val blue = (Color.blue(foreground) * inverse + Color.blue(background) * amount).toInt()
            return Color.rgb(red, green, blue)
        }
    }
}

private class EmojiGridAdapter(
    private val onClick: (String) -> Unit
) : RecyclerView.Adapter<EmojiGridAdapter.Holder>() {
    private val values = mutableListOf<String>()

    fun submit(items: List<String>) {
        values.clear()
        values.addAll(items)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val text = TextView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(42))
            gravity = Gravity.CENTER
            textSize = 25f
            isClickable = true
            isFocusable = true
        }
        return Holder(text, onClick)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(values[position])
    override fun getItemCount() = values.size

    class Holder(view: View, private val onClick: (String) -> Unit) : RecyclerView.ViewHolder(view) {
        private val text = view as TextView
        fun bind(value: String) {
            text.text = value
            text.setOnClickListener { onClick(value) }
        }
    }
}
