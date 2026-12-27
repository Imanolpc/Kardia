package imanolpc.kardia.core.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform

/**
 * Gestor de consentimiento GDPR/privacidad mediante Google UMP SDK.
 * Garantiza cumplimiento normativo antes de solicitar anuncios de AdMob.
 */
object ConsentManager {
    private const val TAG = "KardiaConsent"

    fun canRequestAds(context: Context): Boolean {
        return try {
            UserMessagingPlatform.getConsentInformation(context.applicationContext).canRequestAds()
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo consultar el estado de consentimiento", e)
            false
        }
    }

    /**
     * Solicita la actualización del estado de consentimiento en cada arranque y muestra
     * el formulario si es requerido en el EEE/Reino Unido. Tolerante a fallos offline.
     */
    fun gatherConsent(
        activity: Activity,
        onConsentGathered: (canRequestAds: Boolean) -> Unit
    ) {
        val consentInformation = UserMessagingPlatform.getConsentInformation(activity)
        val params = ConsentRequestParameters.Builder().build()

        consentInformation.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                    if (formError != null) {
                        Log.w(TAG, "Error en formulario de consentimiento (${formError.errorCode}): ${formError.message}")
                    }
                    onConsentGathered(consentInformation.canRequestAds())
                }
            },
            { requestError ->
                Log.w(TAG, "Actualización de consentimiento omitida/offline (${requestError.errorCode}): ${requestError.message}")
                onConsentGathered(consentInformation.canRequestAds())
            }
        )
    }
}
