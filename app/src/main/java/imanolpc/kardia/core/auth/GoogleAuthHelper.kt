package imanolpc.kardia.core.auth

import android.content.Context
import android.content.res.Resources
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import imanolpc.kardia.R

object GoogleAuthHelper {

    suspend fun getGoogleIdToken(context: Context): Result<String> {
        val credentialManager = CredentialManager.create(context)

        // Referencia directa al recurso generado por google-services para evitar que shrinkResources lo elimine
        val webClientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (e: Resources.NotFoundException) {
            ""
        }

        if (webClientId.isBlank()) {
            return Result.failure(
                Exception("Google Sign-In requiere añadir la huella SHA-1 en la consola de Firebase para activar el Web Client ID.")
            )
        }

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val response = credentialManager.getCredential(request = request, context = context)
            val credential = response.credential

            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                Result.success(googleIdTokenCredential.idToken)
            } else {
                Result.failure(Exception("Tipo de credencial recibido no compatible."))
            }
        } catch (e: GetCredentialCancellationException) {
            Result.failure(Exception("Inicio de sesión con Google cancelado."))
        } catch (e: NoCredentialException) {
            Result.failure(Exception("No hay cuentas de Google disponibles en este dispositivo. Añade una cuenta en Ajustes o inicia sesión con correo."))
        } catch (e: GetCredentialException) {
            Result.failure(Exception("Error al conectar con Google: ${e.message}"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
