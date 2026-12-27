package imanolpc.kardia

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.google.firebase.FirebaseApp
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import imanolpc.kardia.core.ads.AdMobManager
import imanolpc.kardia.core.ads.ConsentManager
import imanolpc.kardia.ui.navigation.MainAppNavigation
import imanolpc.kardia.ui.theme.KardiaTheme

class MainActivity : ComponentActivity() {

    private var sharedTextState by mutableStateOf<String?>(null)
    private var sharedUriState by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        FirebaseApp.initializeApp(applicationContext)
        PDFBoxResourceLoader.init(applicationContext)

        if (ConsentManager.canRequestAds(this)) {
            AdMobManager.initialize(applicationContext)
        }
        ConsentManager.gatherConsent(this) { canRequest ->
            if (canRequest) {
                AdMobManager.initialize(applicationContext)
            }
        }

        handleShareIntent(intent)

        setContent {
            KardiaTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainAppNavigation(
                        sharedText = sharedTextState,
                        sharedUri = sharedUriState,
                        onSharedContentConsumed = {
                            sharedTextState = null
                            sharedUriState = null
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return

        val extraText = intent.getStringExtra(Intent.EXTRA_TEXT)
        val extraStream: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }

        when {
            extraStream != null -> sharedUriState = extraStream
            !extraText.isNullOrBlank() -> sharedTextState = extraText
        }
    }
}
