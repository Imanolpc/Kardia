package imanolpc.kardia

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.google.firebase.FirebaseApp
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import imanolpc.kardia.core.ads.AdMobManager
import imanolpc.kardia.core.ads.ConsentManager
import imanolpc.kardia.ui.navigation.MainAppNavigation
import imanolpc.kardia.ui.theme.KardiaTheme

class MainActivity : ComponentActivity() {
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

        setContent {
            KardiaTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainAppNavigation(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                    )
                }
            }
        }
    }
}
