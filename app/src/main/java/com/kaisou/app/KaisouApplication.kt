package com.kaisou.app

// Android framework
import android.app.Application
// Project resources
import com.kaisou.app.core.alerts.ReleaseAlerts
import com.kaisou.app.core.language.TagOrderPreference
import com.kaisou.app.core.cache.AppStore
import com.kaisou.app.core.designsystem.components.Toasts
import com.kaisou.app.core.net.Gates
import com.kaisou.app.features.home.data.HiddenOnHome
import com.kaisou.app.features.home.data.HomeFreshness
import com.kaisou.app.features.home.data.HomeLayout
import com.kaisou.app.features.settings.data.AdultContent
import com.kaisou.app.features.settings.data.UpdateStore
import com.kaisou.app.features.user.data.ListPreference
// Java files and math
import java.io.File

// Sets up what has to be there before any screen
class KaisouApplication : Application() {
    // Starts what the whole app needs before the first screen opens
    override fun onCreate() {
        super.onCreate()
        AppStore.init(File(cacheDir, "store"))
        UpdateStore.init(this)
        ReleaseAlerts.init(this)
        TagOrderPreference.init(this)
        ListPreference.init(this)
        HiddenOnHome.init(this)
        HomeLayout.init(this)
        HomeFreshness.init(this)
        AdultContent.init(this)

        // When AniList asks the app to rest, the island stays and counts down, since pages would otherwise just seem stuck
        Gates.AniList.onRest = { until ->
            Toasts.hold(getString(R.string.rate_limit_title), until, isError = true) { seconds ->
                resources.getQuantityString(R.plurals.rate_limit_wait, seconds, seconds)
            }
        }
    }
}
