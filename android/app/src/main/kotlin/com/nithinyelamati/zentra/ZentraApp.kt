package com.nithinyelamati.zentra

import android.app.Application
import android.os.Build
import android.provider.Settings
import com.nithinyelamati.zentra.data.PcDiscovery
import com.nithinyelamati.zentra.data.PhoneIdentity
import com.nithinyelamati.zentra.data.Prefs
import com.nithinyelamati.zentra.protocol.ZentraLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** App-wide singletons: identity, settings, discovery and the PC link. */
class Graph(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val prefs = Prefs(app)
    val discovery = PcDiscovery(app)
    private val identity = PhoneIdentity.load()
    val link = ZentraLink(identity.keyManager, identity.certDer, deviceName(app), scope)

    private fun deviceName(app: Application): String {
        val userSet = runCatching { Settings.Global.getString(app.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull()
        return userSet?.takeIf { it.isNotBlank() } ?: "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
    }
}

class ZentraApp : Application() {
    val graph by lazy { Graph(this) }
}
