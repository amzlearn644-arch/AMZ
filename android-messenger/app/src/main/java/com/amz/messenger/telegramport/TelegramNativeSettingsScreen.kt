package com.amz.messenger.telegramport

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.amz.messenger.AMZLanguageState
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.target.ImageViewTarget
import com.amz.messenger.R
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.ui.Cells.TextDetailSettingsCell

enum class TelegramSettingsAction {
    EDIT_PROFILE,
    CHAT_APPEARANCE,
    CONTACTS,
    PRIVACY,
    DEVICES,
    APP_LOCK,
    NOTIFICATIONS,
    CLOSE_FRIENDS,
    DATA_STORAGE,
    LANGUAGE,
    ABOUT,
    APPEARANCE,
    SUPPORT,
    SIGN_OUT,
    DELETE_ACCOUNT
}

private sealed interface NativeSettingsEntry {
    val key: String
    data class Header(val title: String) : NativeSettingsEntry { override val key = "header:$title" }
    data class Profile(val name: String, val username: String, val avatarUrl: String?) : NativeSettingsEntry {
        override val key = "profile"
    }
    data class Item(
        val action: TelegramSettingsAction,
        val title: String,
        val subtitle: String
    ) : NativeSettingsEntry { override val key = "item:${action.name}" }
    data class Toggle(val title: String, val subtitle: String, val checked: Boolean) : NativeSettingsEntry {
        override val key = "toggle:dark-theme"
    }
}

private object NativeSettingsDiff : DiffUtil.ItemCallback<NativeSettingsEntry>() {
    override fun areItemsTheSame(oldItem: NativeSettingsEntry, newItem: NativeSettingsEntry) = oldItem.key == newItem.key
    override fun areContentsTheSame(oldItem: NativeSettingsEntry, newItem: NativeSettingsEntry) = oldItem == newItem
}

private class NativeSettingsHolder(val view: View) : RecyclerView.ViewHolder(view)

private class TelegramSettingsProfileCell(context: Context) : LinearLayout(context) {
    private val avatar = ImageView(context)
    private val initials = TextView(context)
    private val name = TextView(context)
    private val username = TextView(context)
    private val hint = TextView(context)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(12), dp(16), dp(12))
        layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(88))
        isClickable = true
        isFocusable = true

        val avatarBox = FrameLayout(context)
        avatarBox.layoutParams = LayoutParams(dp(60), dp(60))
        avatar.layoutParams = FrameLayout.LayoutParams(dp(60), dp(60))
        avatar.scaleType = ImageView.ScaleType.CENTER_CROP
        avatar.background = circle(0xFF5288C1.toInt())
        avatar.clipToOutline = true
        initials.layoutParams = FrameLayout.LayoutParams(dp(60), dp(60))
        initials.gravity = Gravity.CENTER
        initials.textSize = 22f
        initials.setTextColor(Color.WHITE)
        initials.typeface = Typeface.DEFAULT_BOLD
        initials.background = circle(0xFF5288C1.toInt())
        avatarBox.addView(avatar)
        avatarBox.addView(initials)
        addView(avatarBox)

        val column = LinearLayout(context)
        column.orientation = VERTICAL
        column.gravity = Gravity.CENTER_VERTICAL
        column.layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(14)
        }
        name.textSize = 17f
        name.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        username.textSize = 13f
        hint.textSize = 11f
        hint.text = "ویرایش پروفایل"
        hint.setTextColor(0xFF3390EC.toInt())
        username.setTextColor(0xFF8A9AA9.toInt())
        column.addView(name)
        column.addView(username)
        column.addView(hint)
        addView(column)

        val chevron = TextView(context)
        chevron.text = if (LocaleController.isRTL) "‹" else "›"
        chevron.textSize = 27f
        chevron.setTextColor(0xFF8A9AA9.toInt())
        addView(chevron)
        setBackgroundColor(ThemeColors.background(context))
    }

    fun bind(entry: NativeSettingsEntry.Profile) {
        name.text = entry.name.ifBlank { "حساب کاربری" }
        username.text = if (entry.username.isBlank()) "" else "@${entry.username.removePrefix("@")}"
        initials.text = entry.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "R"
        val url = entry.avatarUrl
        if (url.isNullOrBlank()) {
            avatar.visibility = GONE
            initials.visibility = VISIBLE
        } else {
            avatar.visibility = VISIBLE
            initials.visibility = INVISIBLE
            avatar.setImageDrawable(null)
            SingletonImageLoader.get(context).enqueue(
                ImageRequest.Builder(context).data(url).target(ImageViewTarget(avatar)).build()
            )
        }
    }

    private fun circle(color: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
    private fun dp(v: Int) = AndroidUtilities.dp(v)
}

private class TelegramSettingsToggleCell(context: Context) : LinearLayout(context) {
    private val title = TextView(context)
    private val subtitle = TextView(context)
    private val switch = Switch(context)
    private var boundChange: ((Boolean) -> Unit)? = null
    private var suppress = false

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(20), dp(8), dp(20), dp(8))
        layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64))
        val column = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        }
        title.textSize = 16f
        title.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        subtitle.textSize = 12f
        subtitle.setTextColor(0xFF8797A5.toInt())
        column.addView(title)
        column.addView(subtitle)
        addView(column)
        addView(switch)
        switch.setOnCheckedChangeListener { _, checked -> if (!suppress) boundChange?.invoke(checked) }
        setBackgroundColor(ThemeColors.background(context))
    }

    fun bind(entry: NativeSettingsEntry.Toggle, onChanged: (Boolean) -> Unit) {
        title.text = entry.title
        subtitle.text = entry.subtitle
        boundChange = onChanged
        suppress = true
        switch.isChecked = entry.checked
        suppress = false
        setOnClickListener { switch.isChecked = !switch.isChecked }
    }

    private fun dp(v: Int) = AndroidUtilities.dp(v)
}

private class TelegramNativeSettingsAdapter(
    private val onAction: (TelegramSettingsAction) -> Unit,
    private val onThemeToggle: () -> Unit
) : ListAdapter<NativeSettingsEntry, NativeSettingsHolder>(NativeSettingsDiff) {

    override fun getItemViewType(position: Int): Int = when (getItem(position)) {
        is NativeSettingsEntry.Header -> TYPE_HEADER
        is NativeSettingsEntry.Profile -> TYPE_PROFILE
        is NativeSettingsEntry.Toggle -> TYPE_TOGGLE
        is NativeSettingsEntry.Item -> TYPE_ITEM
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NativeSettingsHolder {
        val context = parent.context
        val view = when (viewType) {
            TYPE_HEADER -> TextView(context).apply {
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(0xFF3390EC.toInt())
                gravity = Gravity.CENTER_VERTICAL
                setPadding(AndroidUtilities.dp(21), AndroidUtilities.dp(14), AndroidUtilities.dp(21), AndroidUtilities.dp(5))
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(42))
                setBackgroundColor(ThemeColors.background(context))
            }
            TYPE_PROFILE -> TelegramSettingsProfileCell(context)
            TYPE_TOGGLE -> TelegramSettingsToggleCell(context)
            else -> TextDetailSettingsCell(context).apply {
                setBackgroundColor(ThemeColors.background(context))
                isClickable = true
                isFocusable = true
            }
        }
        return NativeSettingsHolder(view)
    }

    override fun onBindViewHolder(holder: NativeSettingsHolder, position: Int) {
        when (val entry = getItem(position)) {
            is NativeSettingsEntry.Header -> (holder.view as TextView).text = entry.title
            is NativeSettingsEntry.Profile -> {
                (holder.view as TelegramSettingsProfileCell).bind(entry)
                holder.view.setOnClickListener { onAction(TelegramSettingsAction.EDIT_PROFILE) }
            }
            is NativeSettingsEntry.Toggle -> (holder.view as TelegramSettingsToggleCell).bind(entry) { onThemeToggle() }
            is NativeSettingsEntry.Item -> {
                (holder.view as TextDetailSettingsCell).setTextAndValue(entry.title, entry.subtitle, position < itemCount - 1)
                holder.view.setOnClickListener { onAction(entry.action) }
            }
        }
    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_PROFILE = 1
        private const val TYPE_TOGGLE = 2
        private const val TYPE_ITEM = 3
    }
}

private object ThemeColors {
    fun dark(context: Context): Boolean = context.getSharedPreferences("amz_ui_preferences", Context.MODE_PRIVATE)
        .getBoolean("dark_theme", true)
    fun background(context: Context): Int = if (dark(context)) 0xFF17212B.toInt() else Color.WHITE
    fun text(context: Context): Int = if (dark(context)) Color.WHITE else 0xFF222222.toInt()
}

/**
 * Settings list built with a native RecyclerView and the actual upstream
 * Telegram TextDetailSettingsCell. Actions are mapped to Rozhinagram callbacks.
 */
@Composable
fun TelegramNativeSettingsScreen(
    profileName: String,
    username: String,
    avatarUrl: String?,
    darkTheme: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onThemeToggle: () -> Unit,
    onAction: (TelegramSettingsAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestQuery = rememberUpdatedState(query)
    val latestQueryChange = rememberUpdatedState(onQueryChange)
    val latestThemeToggle = rememberUpdatedState(onThemeToggle)
    val latestAction = rememberUpdatedState(onAction)
    val latestProfileName = rememberUpdatedState(profileName)
    val latestUsername = rememberUpdatedState(username)
    val latestAvatar = rememberUpdatedState(avatarUrl)
    val latestDark = rememberUpdatedState(darkTheme)
    val adapter = remember {
        TelegramNativeSettingsAdapter(
            onAction = { latestAction.value(it) },
            onThemeToggle = { latestThemeToggle.value() }
        )
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(ThemeColors.background(context))
            }
            val search = EditText(context).apply {
                hint = "جستجو در تنظیمات"
                isSingleLine = true
                textSize = 15f
                setTextColor(ThemeColors.text(context))
                setHintTextColor(0xFF8797A5.toInt())
                setPadding(AndroidUtilities.dp(16), 0, AndroidUtilities.dp(16), 0)
                background = GradientDrawable().apply {
                    cornerRadius = AndroidUtilities.dp(11).toFloat()
                    setColor(if (latestDark.value) 0xFF232F3D.toInt() else 0xFFF0F2F4.toInt())
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(46)
                ).apply {
                    setMargins(AndroidUtilities.dp(16), AndroidUtilities.dp(9), AndroidUtilities.dp(16), AndroidUtilities.dp(6))
                }
                setText(latestQuery.value)
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                        latestQueryChange.value(s?.toString().orEmpty())
                    }
                    override fun afterTextChanged(s: Editable?) = Unit
                })
            }
            val list = RecyclerView(context).apply {
                layoutManager = LinearLayoutManager(context)
                this.adapter = adapter
                overScrollMode = RecyclerView.OVER_SCROLL_NEVER
                itemAnimator = androidx.recyclerview.widget.DefaultItemAnimator().apply { supportsChangeAnimations = false }
            }
            root.addView(search)
            root.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            root
        },
        update = { root ->
            val search = root.getChildAt(0) as EditText
            if (search.text.toString() != latestQuery.value) {
                search.setText(latestQuery.value)
                search.setSelection(search.text.length)
            }
            root.setBackgroundColor(ThemeColors.background(root.context))
            LocaleController.isRTL = !AMZLanguageState.isEnglish
            val previousDark = root.getTag(android.R.id.content) as? Boolean
            val currentDark = latestDark.value
            if (previousDark != currentDark) {
                (root.getChildAt(1) as RecyclerView).adapter?.notifyDataSetChanged()
                root.setTag(android.R.id.content, currentDark)
            }
            val raw = listOf(
                NativeSettingsEntry.Header("حساب"),
                NativeSettingsEntry.Profile(latestProfileName.value, latestUsername.value, latestAvatar.value),
                NativeSettingsEntry.Header("چت"),
                NativeSettingsEntry.Item(TelegramSettingsAction.CHAT_APPEARANCE, "تنظیمات چت", "پس‌زمینه، رنگ و اندازه نوشته‌ها"),
                NativeSettingsEntry.Item(TelegramSettingsAction.CONTACTS, "همگام‌سازی مخاطبین", "یافتن دوستان در Rozhinagram"),
                NativeSettingsEntry.Header("حریم خصوصی و امنیت"),
                NativeSettingsEntry.Item(TelegramSettingsAction.PRIVACY, "حریم خصوصی", "آخرین بازدید، عکس پروفایل و رسید خواندن"),
                NativeSettingsEntry.Item(TelegramSettingsAction.DEVICES, "دستگاه‌های فعال", "مشاهده و لغو دسترسی دستگاه‌ها"),
                NativeSettingsEntry.Item(TelegramSettingsAction.APP_LOCK, "قفل برنامه", "رمز عبور و اثر انگشت"),
                NativeSettingsEntry.Header("اعلان‌ها"),
                NativeSettingsEntry.Item(TelegramSettingsAction.NOTIFICATIONS, "اعلان‌ها", "تنظیم اعلان‌ها و بی‌صداکردن گفتگوها"),
                NativeSettingsEntry.Item(TelegramSettingsAction.CLOSE_FRIENDS, "دوستان نزدیک استوری", "مدیریت فهرست دوستان نزدیک"),
                NativeSettingsEntry.Header("داده و حافظه"),
                NativeSettingsEntry.Item(TelegramSettingsAction.DATA_STORAGE, "داده و حافظه", "مدیریت حافظه و رسانه‌های موقت"),
                NativeSettingsEntry.Header("زبان"),
                NativeSettingsEntry.Item(TelegramSettingsAction.LANGUAGE, "زبان برنامه", "فارسی / English"),
                NativeSettingsEntry.Header("ظاهر"),
                NativeSettingsEntry.Toggle("حالت تاریک", if (latestDark.value) "فعال" else "غیرفعال", latestDark.value),
                NativeSettingsEntry.Item(TelegramSettingsAction.APPEARANCE, "رنگ و ظاهر", "انتخاب تم و رنگ اصلی"),
                NativeSettingsEntry.Header("درباره و پشتیبانی"),
                NativeSettingsEntry.Item(TelegramSettingsAction.ABOUT, "درباره Rozhinagram", "اطلاعات نسخه و سازنده"),
                NativeSettingsEntry.Item(TelegramSettingsAction.SUPPORT, "تماس با پشتیبانی", "@Ammmin_33"),
                NativeSettingsEntry.Item(TelegramSettingsAction.SIGN_OUT, "خروج از حساب", "خروج از این دستگاه"),
                NativeSettingsEntry.Item(TelegramSettingsAction.DELETE_ACCOUNT, "حذف حساب کاربری", "حذف دائمی حساب و اطلاعات")
            )
            val filter = latestQuery.value.trim().lowercase()
            val filtered = if (filter.isBlank()) raw else {
                val output = mutableListOf<NativeSettingsEntry>()
                var pendingHeader: NativeSettingsEntry.Header? = null
                for (entry in raw) {
                    if (entry is NativeSettingsEntry.Header) pendingHeader = entry
                    else if (entry.toString().lowercase().contains(filter)) {
                        pendingHeader?.let { if (output.lastOrNull() != it) output.add(it) }
                        output.add(entry)
                    }
                }
                output
            }
            val list = root.getChildAt(1) as RecyclerView
            if (adapter.currentList != filtered) adapter.submitList(filtered)
            if (list.adapter !== adapter) list.adapter = adapter
        }
    )
}
