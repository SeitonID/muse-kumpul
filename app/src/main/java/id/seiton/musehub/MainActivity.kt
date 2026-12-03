package id.seiton.musehub

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import id.seiton.musehub.ui.MuseHubApp
import id.seiton.musehub.ui.MuseHubViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: MuseHubViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MuseHubApp(viewModel)
        }
    }
}
