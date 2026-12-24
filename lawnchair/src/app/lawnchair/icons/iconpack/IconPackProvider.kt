package app.lawnchair.icons.iconpack

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.os.Process
import android.os.UserHandle
import app.lawnchair.icons.ClockMetadata
import app.lawnchair.icons.picker.IconEntry
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.dagger.LauncherAppComponent
import com.android.launcher3.dagger.LauncherAppSingleton
import com.android.launcher3.icons.ClockDrawableWrapper
import com.android.launcher3.util.DaggerSingletonObject
import com.android.launcher3.util.SafeCloseable
import java.io.File
import javax.inject.Inject

@LauncherAppSingleton
class IconPackProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : SafeCloseable {

    private val iconPacks = mutableMapOf<String, IconPack?>()

    fun getIconPackOrSystem(packageName: String): IconPack? {
        if (packageName.isEmpty()) return SystemIconPack(context, packageName)
        return getIconPack(packageName)
    }

    fun getIconPack(packageName: String): IconPack? {
        if (packageName.isEmpty() || packageName == LOCAL_ICON_PACK) {
            return null
        }
        return iconPacks.getOrPut(packageName) {
            try {
                CustomIconPack(context, packageName)
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }
    }

    fun getClockMetadata(iconEntry: IconEntry): ClockMetadata? {
        if (iconEntry.packPackageName == LOCAL_ICON_PACK) return null
        val iconPack = getIconPackOrSystem(iconEntry.packPackageName) ?: return null
        return iconPack.getClock(iconEntry)
    }

    fun getDrawable(iconEntry: IconEntry, iconDpi: Int, user: UserHandle): Drawable? {
        if (iconEntry.packPackageName == LOCAL_ICON_PACK) {
            return loadLocalDrawable(iconEntry.name)
        }

        val iconPack = getIconPackOrSystem(iconEntry.packPackageName) ?: return null
        iconPack.loadBlocking()
        val drawable = iconPack.getIcon(iconEntry, iconDpi) ?: return null
        val clockMetadata =
            if (user == Process.myUserHandle()) iconPack.getClock(iconEntry) else null
        try {
            if (clockMetadata != null) {
                return ClockDrawableWrapper.forMeta(Build.VERSION.SDK_INT, clockMetadata) {
                    drawable
                } ?: drawable
            }
        } catch (t: Throwable) {
            // Ignore
        }

        return drawable
    }

    private fun loadLocalDrawable(fileName: String): Drawable? {
        return runCatching {
            val file = File(File(context.filesDir, CUSTOM_ICONS_DIR), fileName)
            if (!file.exists()) return null
            val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return null
            val bitmapDrawable = BitmapDrawable(context.resources, bitmap)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val extraInset = AdaptiveIconDrawable.getExtraInsetFraction()
                val insetFraction = extraInset / (1f + 2f * extraInset)
                AdaptiveIconDrawable(
                    ColorDrawable(Color.TRANSPARENT),
                    InsetDrawable(bitmapDrawable, insetFraction),
                )
            } else {
                bitmapDrawable
            }
        }.getOrNull()
    }

    override fun close() {
        TODO("Not yet implemented")
    }

    companion object {
        const val LOCAL_ICON_PACK = "__local_gallery__"
        const val CUSTOM_ICONS_DIR = "custom_icons"

        @JvmField
        val INSTANCE = DaggerSingletonObject(LauncherAppComponent::getIconPackProvider)
    }
}
