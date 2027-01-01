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
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.target.ImageViewTarget
import com.amz.messenger.R
import com.amz.messenger.data.ProfilePhoto
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.ui.Cells.TextDetailSettingsCell

private object TelegramAccountUi {
    fun dark(context: Context) = context.getSharedPreferences("amz_ui_preferences", Context.MODE_PRIVATE)
        .getBoolean("dark_theme", true)
    fun surface(context: Context) = if (dark(context)) 0xFF17212B.toInt() else Color.WHITE
    fun elevated(context: Context) = if (dark(context)) 0xFF202B36.toInt() else 0xFFF1F3F5.toInt()
    fun primary(context: Context) = if (dark(context)) Color.WHITE else 0xFF202124.toInt()
    fun secondary(context: Context) = if (dark(context)) 0xFF91A0AE.toInt() else 0xFF70777D.toInt()
    fun accent(context: Context) = 0xFF3390EC.toInt()
    fun dp(value: Int) = AndroidUtilities.dp(value)
    fun section(context: Context, title: String): TextView = TextView(context).apply {
        text = title
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(accent(context))
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(20), dp(17), dp(20), dp(7))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(43))
    }
    fun button(context: Context, title: String, destructive: Boolean = false, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = title
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(if (destructive) 0xFFE05A55.toInt() else accent(context))
            background = rounded(elevated(context), 11)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
    fun rounded(color: Int, radius: Int = 12) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(radius).toFloat()
        setColor(color)
    }
    fun applyImage(context: Context, view: ImageView, url: String?) {
        view.setImageDrawable(null)
        if (url.isNullOrBlank()) return
        SingletonImageLoader.get(context).enqueue(
            ImageRequest.Builder(context).data(url).target(ImageViewTarget(view)).build()
        )
    }
}

@Composable
fun TelegramNativeProfileContent(
    displayName: String,
    username: String,
    phoneNumber: String,
    bio: String,
    avatarUrl: String?,
    photos: List<ProfilePhoto>,
    galleryBusy: Boolean,
    saving: Boolean,
    onDisplayNameChange: (String) -> Unit,
    onBioChange: (String) -> Unit,
    onChangeMainPhoto: () -> Unit,
    onDeleteMainPhoto: () -> Unit,
    onAddGalleryPhoto: () -> Unit,
    onDeleteGalleryPhoto: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentName = rememberUpdatedState(displayName)
    val currentBio = rememberUpdatedState(bio)
    val currentPhotos = rememberUpdatedState(photos)
    val nameChange = rememberUpdatedState(onDisplayNameChange)
    val bioChange = rememberUpdatedState(onBioChange)
    val mainPhoto = rememberUpdatedState(onChangeMainPhoto)
    val deletePhoto = rememberUpdatedState(onDeleteMainPhoto)
    val addPhoto = rememberUpdatedState(onAddGalleryPhoto)
    val deleteGallery = rememberUpdatedState(onDeleteGalleryPhoto)
    val save = rememberUpdatedState(onSave)
    val isSaving = rememberUpdatedState(saving)
    AndroidView(
        modifier = modifier,
        factory = { context ->
            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 0, 0, TelegramAccountUi.dp(22))
                setBackgroundColor(TelegramAccountUi.surface(context))
            }
            val hero = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(TelegramAccountUi.dp(20), TelegramAccountUi.dp(22), TelegramAccountUi.dp(20), TelegramAccountUi.dp(18))
            }
            val avatar = ImageView(context).apply {
                layoutParams = LinearLayout.LayoutParams(TelegramAccountUi.dp(112), TelegramAccountUi.dp(112))
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = TelegramAccountUi.rounded(TelegramAccountUi.elevated(context), 56)
                clipToOutline = true
            }
            hero.addView(avatar)
            val heroName = TextView(context).apply {
                textSize = 19f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(TelegramAccountUi.primary(context))
                gravity = Gravity.CENTER
                setPadding(0, TelegramAccountUi.dp(10), 0, TelegramAccountUi.dp(3))
            }
            hero.addView(heroName)
            val heroUsername = TextView(context).apply {
                textSize = 13f
                setTextColor(TelegramAccountUi.secondary(context))
                gravity = Gravity.CENTER
            }
            hero.addView(heroUsername)
            root.addView(hero)
            root.addView(TelegramAccountUi.section(context, "تصویر حساب"))
            val changePhoto = TelegramAccountUi.button(context, "تغییر عکس اصلی پروفایل") { mainPhoto.value() }
            root.addView(changePhoto, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(TelegramAccountUi.dp(16), 0, TelegramAccountUi.dp(16), TelegramAccountUi.dp(8))
            })
            val removePhoto = TelegramAccountUi.button(context, "حذف عکس اصلی پروفایل", destructive = true) { deletePhoto.value() }
            root.addView(removePhoto, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(TelegramAccountUi.dp(16), 0, TelegramAccountUi.dp(16), TelegramAccountUi.dp(8))
            })
            root.addView(TelegramAccountUi.section(context, "گالری عکس‌های پروفایل"))
            val gallery = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(TelegramAccountUi.dp(16), TelegramAccountUi.dp(5), TelegramAccountUi.dp(16), TelegramAccountUi.dp(10))
            }
            val galleryScroll = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                addView(gallery)
            }
            root.addView(galleryScroll)
            val addGallery = TelegramAccountUi.button(context, "افزودن عکس پروفایل") { addPhoto.value() }
            root.addView(addGallery, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(TelegramAccountUi.dp(16), 0, TelegramAccountUi.dp(16), TelegramAccountUi.dp(8))
            })

            root.addView(TelegramAccountUi.section(context, "اطلاعات حساب"))
            val usernameCell = TextDetailSettingsCell(context).apply {
                setTextAndValue("نام کاربری", "@${username}", true)
                setBackgroundColor(TelegramAccountUi.surface(context))
            }
            val phoneCell = TextDetailSettingsCell(context).apply {
                setTextAndValue("شماره تلفن", phoneNumber, false)
                setBackgroundColor(TelegramAccountUi.surface(context))
            }
            root.addView(usernameCell, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, TelegramAccountUi.dp(65)))
            root.addView(phoneCell, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, TelegramAccountUi.dp(65)))
            val phoneHint = TextView(context).apply {
                text = "شناسه و شماره تلفن فعلاً برای جلوگیری از تغییر ناسازگار با حساب، فقط‌خواندنی هستند."
                textSize = 11f
                setTextColor(TelegramAccountUi.secondary(context))
                setPadding(TelegramAccountUi.dp(20), TelegramAccountUi.dp(6), TelegramAccountUi.dp(20), TelegramAccountUi.dp(10))
            }
            root.addView(phoneHint)

            root.addView(TelegramAccountUi.section(context, "اطلاعات عمومی"))
            val nameInput = EditText(context).apply {
                hint = "نام نمایشی"
                textSize = 15f
                setTextColor(TelegramAccountUi.primary(context))
                setHintTextColor(TelegramAccountUi.secondary(context))
                maxLines = 1
                background = TelegramAccountUi.rounded(TelegramAccountUi.elevated(context))
                setPadding(TelegramAccountUi.dp(14), TelegramAccountUi.dp(12), TelegramAccountUi.dp(14), TelegramAccountUi.dp(12))
                setSingleLine(true)
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                        nameChange.value(s?.toString().orEmpty().take(40))
                    }
                    override fun afterTextChanged(s: Editable?) = Unit
                })
            }
            root.addView(nameInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, TelegramAccountUi.dp(52)).apply {
                setMargins(TelegramAccountUi.dp(16), 0, TelegramAccountUi.dp(16), TelegramAccountUi.dp(10))
            })
            val bioInput = EditText(context).apply {
                hint = "دربارهٔ من"
                textSize = 14f
                setTextColor(TelegramAccountUi.primary(context))
                setHintTextColor(TelegramAccountUi.secondary(context))
                minLines = 3
                maxLines = 5
                gravity = Gravity.TOP or Gravity.START
                background = TelegramAccountUi.rounded(TelegramAccountUi.elevated(context))
                setPadding(TelegramAccountUi.dp(14), TelegramAccountUi.dp(12), TelegramAccountUi.dp(14), TelegramAccountUi.dp(12))
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                        bioChange.value(s?.toString().orEmpty().take(160))
                    }
                    override fun afterTextChanged(s: Editable?) = Unit
                })
            }
            root.addView(bioInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, TelegramAccountUi.dp(104)).apply {
                setMargins(TelegramAccountUi.dp(16), 0, TelegramAccountUi.dp(16), TelegramAccountUi.dp(12))
            })
            val saveButton = Button(context).apply {
                text = "ذخیره تغییرات"
                setOnClickListener { save.value() }
            }
            root.addView(saveButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, TelegramAccountUi.dp(50)).apply {
                setMargins(TelegramAccountUi.dp(16), TelegramAccountUi.dp(8), TelegramAccountUi.dp(16), TelegramAccountUi.dp(8))
            })
            root.tag = ProfileViews(avatar, heroName, heroUsername, removePhoto, gallery, addGallery, nameInput, bioInput, saveButton)
            val scroll = ScrollView(context).apply {
                isFillViewport = true
                addView(root)
            }
            scroll
        },
        update = { scroll ->
            val root = scroll.getChildAt(0) as LinearLayout
            val views = root.tag as ProfileViews
            TelegramAccountUi.applyImage(scroll.context, views.avatar, avatarUrl)
            views.heroName.text = currentName.value
            views.heroUsername.text = "@${username.removePrefix("@")}"
            views.removePhoto.visibility = if (avatarUrl.isNullOrBlank()) View.GONE else View.VISIBLE
            if (views.nameInput.text.toString() != currentName.value) views.nameInput.setText(currentName.value)
            if (views.bioInput.text.toString() != currentBio.value) views.bioInput.setText(currentBio.value)
            views.saveButton.isEnabled = !isSaving.value && currentName.value.trim().length >= 2
            views.saveButton.text = if (isSaving.value) "در حال ذخیره…" else "ذخیره تغییرات"
            views.addGallery.isEnabled = currentPhotos.value.size < 6 && !galleryBusy
            views.addGallery.text = if (galleryBusy) "در حال افزودن عکس…" else "افزودن عکس پروفایل • ${currentPhotos.value.size}/6"
            views.gallery.removeAllViews()
            currentPhotos.value.sortedBy { it.position }.forEach { photo ->
                val tile = FrameLayout(scroll.context).apply {
                    layoutParams = LinearLayout.LayoutParams(TelegramAccountUi.dp(72), TelegramAccountUi.dp(72)).apply {
                        marginEnd = TelegramAccountUi.dp(10)
                    }
                }
                val image = ImageView(scroll.context).apply {
                    layoutParams = FrameLayout.LayoutParams(TelegramAccountUi.dp(72), TelegramAccountUi.dp(72))
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    background = TelegramAccountUi.rounded(TelegramAccountUi.elevated(scroll.context), 10)
                    clipToOutline = true
                }
                TelegramAccountUi.applyImage(scroll.context, image, photo.signedUrl)
                val remove = TextView(scroll.context).apply {
                    text = "×"
                    textSize = 17f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    background = TelegramAccountUi.rounded(0xCCB83232.toInt(), 16)
                    layoutParams = FrameLayout.LayoutParams(TelegramAccountUi.dp(24), TelegramAccountUi.dp(24), Gravity.TOP or Gravity.END)
                    setOnClickListener { deleteGallery.value(photo.id) }
                }
                tile.addView(image)
                tile.addView(remove)
                views.gallery.addView(tile)
            }
        }
    )
}


@Composable
fun TelegramNativePeerProfileContent(
    displayName: String,
    username: String,
    bio: String?,
    avatarUrl: String?,
    photos: List<ProfilePhoto>,
    showPhoto: Boolean,
    lastSeen: String,
    onCopyUsername: () -> Unit,
    onPhotoClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val nameState = rememberUpdatedState(displayName)
    val bioState = rememberUpdatedState(bio)
    val photoListState = rememberUpdatedState(photos)
    val canShowPhoto = rememberUpdatedState(showPhoto)
    val avatarState = rememberUpdatedState(avatarUrl)
    val usernameClick = rememberUpdatedState(onCopyUsername)
    val photoClick = rememberUpdatedState(onPhotoClick)
    val lastSeenState = rememberUpdatedState(lastSeen)
    AndroidView(
        modifier = modifier,
        factory = { context ->
            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(TelegramAccountUi.dp(18), TelegramAccountUi.dp(24), TelegramAccountUi.dp(18), TelegramAccountUi.dp(28))
                setBackgroundColor(TelegramAccountUi.surface(context))
                gravity = Gravity.CENTER_HORIZONTAL
            }
            val hero = ImageView(context).apply {
                layoutParams = LinearLayout.LayoutParams(TelegramAccountUi.dp(136), TelegramAccountUi.dp(136))
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = TelegramAccountUi.rounded(TelegramAccountUi.elevated(context), 68)
                clipToOutline = true
                setOnClickListener { (tag as? String)?.takeIf { it.isNotBlank() }?.let { url -> photoClick.value(url) } }
            }
            root.addView(hero)
            val name = TextView(context).apply {
                textSize = 23f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(TelegramAccountUi.primary(context))
                gravity = Gravity.CENTER
                setPadding(0, TelegramAccountUi.dp(13), 0, TelegramAccountUi.dp(3))
            }
            root.addView(name)
            val usernameRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setPadding(TelegramAccountUi.dp(8), TelegramAccountUi.dp(3), TelegramAccountUi.dp(8), TelegramAccountUi.dp(3))
                setOnClickListener { usernameClick.value() }
            }
            val user = TextView(context).apply {
                textSize = 14f
                setTextColor(TelegramAccountUi.accent(context))
            }
            val copy = TextView(context).apply {
                text = "  ⧉"
                textSize = 18f
                setTextColor(TelegramAccountUi.accent(context))
            }
            usernameRow.addView(user)
            usernameRow.addView(copy)
            root.addView(usernameRow)
            val sectionPhotos = TelegramAccountUi.section(context, "عکس‌های پروفایل")
            val gallery = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, TelegramAccountUi.dp(6), 0, TelegramAccountUi.dp(14))
            }
            val galleryScroll = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                addView(gallery)
            }
            root.addView(sectionPhotos)
            root.addView(galleryScroll)
            val aboutLabel = TelegramAccountUi.section(context, "دربارهٔ من")
            val about = TextView(context).apply {
                textSize = 14f
                setTextColor(TelegramAccountUi.secondary(context))
                gravity = if (LocaleController.isRTL) Gravity.RIGHT else Gravity.LEFT
                setPadding(TelegramAccountUi.dp(4), TelegramAccountUi.dp(3), TelegramAccountUi.dp(4), TelegramAccountUi.dp(12))
            }
            root.addView(aboutLabel)
            root.addView(about)
            val lastSeenRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(TelegramAccountUi.dp(4), TelegramAccountUi.dp(13), TelegramAccountUi.dp(4), TelegramAccountUi.dp(8))
            }
            val lastSeenTitle = TextView(context).apply {
                text = "آخرین بازدید"
                textSize = 13f
                setTextColor(TelegramAccountUi.primary(context))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val lastSeenValue = TextView(context).apply {
                textSize = 12f
                setTextColor(TelegramAccountUi.secondary(context))
            }
            lastSeenRow.addView(lastSeenTitle)
            lastSeenRow.addView(lastSeenValue)
            root.addView(lastSeenRow)
            root.tag = PeerProfileViews(hero, name, user, galleryScroll, gallery, sectionPhotos, aboutLabel, about, lastSeenValue)
            root
        },
        update = { root ->
            val views = root.tag as PeerProfileViews
            val shownAvatar = avatarState.value.takeIf { canShowPhoto.value }
            TelegramAccountUi.applyImage(root.context, views.avatar, shownAvatar)
            views.avatar.tag = shownAvatar
            views.avatar.isClickable = !shownAvatar.isNullOrBlank()
            views.avatar.visibility = View.VISIBLE
            views.name.text = nameState.value
            views.username.text = "@${username.removePrefix("@")}"
            views.lastSeen.text = lastSeenState.value
            views.about.text = bioState.value.orEmpty()
            val visiblePhotos = if (canShowPhoto.value) photoListState.value.filter { !it.signedUrl.isNullOrBlank() } else emptyList()
            views.photosTitle.visibility = if (visiblePhotos.isEmpty()) View.GONE else View.VISIBLE
            views.photosScroll.visibility = if (visiblePhotos.isEmpty()) View.GONE else View.VISIBLE
            views.gallery.removeAllViews()
            visiblePhotos.forEach { photo ->
                val image = ImageView(root.context).apply {
                    layoutParams = LinearLayout.LayoutParams(TelegramAccountUi.dp(88), TelegramAccountUi.dp(88)).apply {
                        marginEnd = TelegramAccountUi.dp(9)
                    }
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    background = TelegramAccountUi.rounded(TelegramAccountUi.elevated(root.context), 10)
                    clipToOutline = true
                    setOnClickListener { photo.signedUrl?.let { photoClick.value(it) } }
                }
                TelegramAccountUi.applyImage(root.context, image, photo.signedUrl)
                views.gallery.addView(image)
            }
            val hasBio = !bioState.value.isNullOrBlank()
            views.aboutTitle.visibility = if (hasBio) View.VISIBLE else View.GONE
            views.about.visibility = if (hasBio) View.VISIBLE else View.GONE
        }
    )
}

private data class PeerProfileViews(
    val avatar: ImageView,
    val name: TextView,
    val username: TextView,
    val photosScroll: HorizontalScrollView,
    val gallery: LinearLayout,
    val photosTitle: TextView,
    val aboutTitle: TextView,
    val about: TextView,
    val lastSeen: TextView
)

private data class ProfileViews(
    val avatar: ImageView,
    val heroName: TextView,
    val heroUsername: TextView,
    val removePhoto: TextView,
    val gallery: LinearLayout,
    val addGallery: TextView,
    val nameInput: EditText,
    val bioInput: EditText,
    val saveButton: Button
)

@Composable
fun TelegramNativePrivacyContent(
    lastSeen: String,
    photo: String,
    typing: String,
    receipts: Boolean,
    searchable: Boolean,
    busy: Boolean,
    onLastSeenChange: (String) -> Unit,
    onPhotoChange: (String) -> Unit,
    onTypingChange: (String) -> Unit,
    onReceiptsChange: (Boolean) -> Unit,
    onSearchableChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lastSeenState = rememberUpdatedState(lastSeen)
    val photoState = rememberUpdatedState(photo)
    val typingState = rememberUpdatedState(typing)
    val receiptsState = rememberUpdatedState(receipts)
    val searchableState = rememberUpdatedState(searchable)
    val busyState = rememberUpdatedState(busy)
    val lastChanged = rememberUpdatedState(onLastSeenChange)
    val photoChanged = rememberUpdatedState(onPhotoChange)
    val typingChanged = rememberUpdatedState(onTypingChange)
    val receiptsChanged = rememberUpdatedState(onReceiptsChange)
    val searchableChanged = rememberUpdatedState(onSearchableChange)
    val save = rememberUpdatedState(onSave)
    AndroidView(
        modifier = modifier,
        factory = { context ->
            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 0, 0, TelegramAccountUi.dp(24))
                setBackgroundColor(TelegramAccountUi.surface(context))
            }
            fun addSection(title: String) { root.addView(TelegramAccountUi.section(context, title)) }
            fun addVisibilityRow(title: String, key: String, current: () -> String, change: (String) -> Unit) {
                val container = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(TelegramAccountUi.dp(20), TelegramAccountUi.dp(8), TelegramAccountUi.dp(20), TelegramAccountUi.dp(10))
                    setBackgroundColor(TelegramAccountUi.surface(context))
                }
                container.addView(TextView(context).apply {
                    text = title
                    textSize = 15f
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(TelegramAccountUi.primary(context))
                })
                container.addView(TextView(context).apply {
                    text = "چه کسانی می‌توانند این مورد را ببینند؟"
                    textSize = 11f
                    setTextColor(TelegramAccountUi.secondary(context))
                    setPadding(0, TelegramAccountUi.dp(2), 0, TelegramAccountUi.dp(4))
                })
                val group = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val options = listOf("everyone" to "همه", "contacts" to "مخاطبین", "nobody" to "هیچ‌کس")
                options.forEach { (value, label) ->
                    val radio = RadioButton(context).apply {
                        text = label
                        textSize = 11f
                        setTextColor(TelegramAccountUi.primary(context))
                        buttonTintList = android.content.res.ColorStateList.valueOf(TelegramAccountUi.accent(context))
                        isChecked = current() == value
                        setOnClickListener { change(value) }
                        layoutParams = LinearLayout.LayoutParams(0, TelegramAccountUi.dp(42), 1f)
                        tag = value
                    }
                    group.addView(radio)
                }
                container.addView(group)
                root.addView(container)
                root.addView(View(context).apply {
                    setBackgroundColor(0x22888888)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, TelegramAccountUi.dp(1))
                })
            }
            addSection("حریم خصوصی")
            addVisibilityRow("آخرین بازدید و وضعیت آنلاین", "last_seen", { lastSeenState.value }, { lastChanged.value(it) })
            addVisibilityRow("عکس پروفایل", "photo", { photoState.value }, { photoChanged.value(it) })
            addVisibilityRow("وضعیت در حال نوشتن", "typing", { typingState.value }, { typingChanged.value(it) })
            addSection("تعاملات")
            fun addSwitch(title: String, subtitle: String, initial: Boolean, change: (Boolean) -> Unit) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(TelegramAccountUi.dp(20), TelegramAccountUi.dp(9), TelegramAccountUi.dp(20), TelegramAccountUi.dp(9))
                }
                val labels = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                labels.addView(TextView(context).apply {
                    text = title
                    textSize = 15f
                    setTextColor(TelegramAccountUi.primary(context))
                })
                labels.addView(TextView(context).apply {
                    text = subtitle
                    textSize = 11f
                    setTextColor(TelegramAccountUi.secondary(context))
                })
                row.addView(labels)
                val switch = android.widget.Switch(context).apply {
                    isChecked = initial
                    setOnCheckedChangeListener { _, checked -> change(checked) }
                }
                row.addView(switch)
                root.addView(row)
                root.addView(View(context).apply {
                    setBackgroundColor(0x22888888)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, TelegramAccountUi.dp(1))
                })
            }
            addSwitch("قابلیت جستجوی حساب", "با خاموش‌کردن، حساب در جستجوی عمومی نمایش داده نمی‌شود.", searchableState.value) { searchableChanged.value(it) }
            addSwitch("رسید خواندن پیام‌ها", "با خاموش‌کردن، رسید خواندن برای دیگران ارسال نمی‌شود.", receiptsState.value) { receiptsChanged.value(it) }
            root.addView(TextView(context).apply {
                text = "مخاطبین در روژیناگرام یعنی افرادی که با آن‌ها گفتگوی مستقیم مشترک داری."
                textSize = 11f
                setTextColor(TelegramAccountUi.secondary(context))
                setPadding(TelegramAccountUi.dp(20), TelegramAccountUi.dp(14), TelegramAccountUi.dp(20), TelegramAccountUi.dp(14))
            })
            val saveButton = TelegramAccountUi.button(context, "ذخیره تنظیمات") { save.value() }
            saveButton.tag = "save"
            root.addView(saveButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(TelegramAccountUi.dp(16), TelegramAccountUi.dp(12), TelegramAccountUi.dp(16), TelegramAccountUi.dp(8))
            })
            root
        },
        update = { root ->
            val saveButton = root.findViewWithTag<TextView>("save")
            saveButton.isEnabled = !busyState.value
            saveButton.text = if (busyState.value) "در حال ذخیره…" else "ذخیره تنظیمات"
            // Refresh radio/switch states without recreating the list or losing scroll.
            val expected = listOf(
                lastSeenState.value, photoState.value, typingState.value
            )
            val groups = mutableListOf<LinearLayout>()
            for (i in 0 until root.childCount) {
                val child = root.getChildAt(i)
                if (child is LinearLayout && child.childCount > 1 && child.getChildAt(0) is TextView &&
                    child.getChildAt(1) is TextView && child.getChildAt(2) is LinearLayout
                ) groups.add(child)
            }
            groups.take(3).forEachIndexed { index, group ->
                val row = group.getChildAt(2) as? LinearLayout ?: return@forEachIndexed
                val selected = expected.getOrNull(index) ?: return@forEachIndexed
                for (j in 0 until row.childCount) {
                    val radio = row.getChildAt(j) as? RadioButton ?: continue
                    radio.isChecked = radio.tag == selected
                }
            }
        }
    )
}
