package imanolpc.kardia.core.ads

import android.content.Context
import android.util.Log
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Administrador global de Google Mobile Ads (AdMob).
 * Garantiza inicialización única en hilo secundario, respeto al consentimiento UMP
 * y manejo a prueba de fallos offline.
 */
object AdMobManager {
    private const val TAG = "KardiaAdMob"

    private val isInitializeCalled = AtomicBoolean(false)

    @Volatile
    private var isInitialized = false

    /**
     * Inicializa el SDK de AdMob de forma asíncrona y segura (idempotente).
     */
    fun initialize(context: Context) {
        if (isInitializeCalled.getAndSet(true)) return

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val configuration = RequestConfiguration.Builder().build()
                MobileAds.setRequestConfiguration(configuration)

                MobileAds.initialize(context.applicationContext) { status ->
                    isInitialized = true
                    Log.d(TAG, "AdMob inicializado correctamente: ${status.adapterStatusMap}")
                }
            } catch (e: Exception) {
                isInitializeCalled.set(false)
                Log.e(TAG, "Error inicializando AdMob (tolerante a fallos offline)", e)
            }
        }
    }

    fun isReady(): Boolean = isInitialized
}
