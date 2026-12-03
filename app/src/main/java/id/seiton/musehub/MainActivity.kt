package id.seiton.musehub

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.webkit.ValueCallback
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import id.seiton.musehub.ui.MuseHubApp
import id.seiton.musehub.ui.MuseHubViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: MuseHubViewModel by viewModels()
    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null

    private val webFileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val cb = pendingFileCallback
        pendingFileCallback = null
        if (cb == null) return@registerForActivityResult
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val uris = mutableListOf<Uri>()
            val clip = data?.clipData
            if (clip != null) {
                for (i in 0 until clip.itemCount) {
                    clip.getItemAt(i)?.uri?.let { uris.add(it) }
                }
            } else {
                data?.data?.let { uris.add(it) }
            }
            cb.onReceiveValue(if (uris.isNotEmpty()) uris.toTypedArray() else null)
        } else {
            cb.onReceiveValue(null)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel.webViewHost.onFileChooserRequested = { cb, intent ->
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = cb
            try {
                webFileChooserLauncher.launch(intent)
            } catch (_: Exception) {
                pendingFileCallback = null
                cb.onReceiveValue(null)
            }
        }
        setContent {
            MuseHubApp(viewModel)
        }
    }

    override fun onDestroy() {
        viewModel.webViewHost.onFileChooserRequested = null
        pendingFileCallback?.onReceiveValue(null)
        pendingFileCallback = null
        super.onDestroy()
    }
}
