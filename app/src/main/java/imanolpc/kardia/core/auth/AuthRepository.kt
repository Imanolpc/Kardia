package imanolpc.kardia.core.auth

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class AuthRepository {
    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    /**
     * Emite la sesión de usuario actual.
     * Si el usuario ya había iniciado sesión, Firebase la carga inmediatamente de la memoria local
     * persistida, funcionando 100% offline sin necesidad de cobertura.
     */
    val authStateFlow: Flow<UserSession?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            val user = firebaseAuth.currentUser
            trySend(user?.toUserSession())
        }
        auth.addAuthStateListener(listener)
        // Emitir estado inicial inmediatamente
        trySend(auth.currentUser?.toUserSession())

        awaitClose {
            auth.removeAuthStateListener(listener)
        }
    }

    val currentSession: UserSession?
        get() = auth.currentUser?.toUserSession()

    val isLoggedIn: Boolean
        get() = auth.currentUser != null

    suspend fun signInWithEmail(email: String, pass: String): Result<UserSession> = withContext(Dispatchers.IO) {
        try {
            val authResult = auth.signInWithEmailAndPassword(email.trim(), pass).await()
            val user = authResult.user ?: throw Exception("No se pudo obtener el usuario autenticado.")
            Result.success(user.toUserSession())
        } catch (e: Exception) {
            Result.failure(Exception(formatAuthError(e)))
        }
    }

    suspend fun signUpWithEmail(email: String, pass: String, displayName: String): Result<UserSession> = withContext(Dispatchers.IO) {
        try {
            val authResult = auth.createUserWithEmailAndPassword(email.trim(), pass).await()
            val user = authResult.user ?: throw Exception("Error creando cuenta de usuario.")
            
            if (displayName.isNotBlank()) {
                val profileUpdates = UserProfileChangeRequest.Builder()
                    .setDisplayName(displayName.trim())
                    .build()
                user.updateProfile(profileUpdates).await()
            }

            Result.success(user.toUserSession())
        } catch (e: Exception) {
            Result.failure(Exception(formatAuthError(e)))
        }
    }

    suspend fun signInWithGoogleCredential(idToken: String): Result<UserSession> = withContext(Dispatchers.IO) {
        try {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            val authResult = auth.signInWithCredential(credential).await()
            val user = authResult.user ?: throw Exception("No se pudo iniciar sesión con Google.")
            Result.success(user.toUserSession())
        } catch (e: Exception) {
            Result.failure(Exception(formatAuthError(e)))
        }
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            auth.sendPasswordResetEmail(email.trim()).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(formatAuthError(e)))
        }
    }

    suspend fun deleteAccount(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val user = auth.currentUser ?: throw Exception("No hay ninguna sesión activa.")
            user.delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(formatAuthError(e)))
        }
    }

    fun signOut() {
        auth.signOut()
    }

    private fun FirebaseUser.toUserSession(): UserSession {
        return UserSession(
            uid = uid,
            email = email,
            displayName = displayName,
            photoUrl = photoUrl?.toString(),
            isAnonymous = isAnonymous
        )
    }

    private fun formatAuthError(exception: Exception): String {
        val message = exception.message ?: ""
        return when {
            message.contains("ERROR_INVALID_CUSTOM_TOKEN") -> "Token de acceso inválido."
            message.contains("ERROR_CUSTOM_TOKEN_MISMATCH") -> "El token de acceso no coincide."
            message.contains("ERROR_INVALID_CREDENTIAL") -> "Credenciales no válidas. Comprueba el correo o la contraseña."
            message.contains("ERROR_INVALID_EMAIL") || message.contains("badly formatted") -> "El formato del correo electrónico no es válido."
            message.contains("ERROR_WRONG_PASSWORD") -> "Contraseña incorrecta."
            message.contains("ERROR_USER_MISMATCH") -> "Las credenciales no coinciden con la cuenta anterior."
            message.contains("ERROR_REQUIRES_RECENT_LOGIN") -> "Por seguridad, vuelve a iniciar sesión antes de continuar."
            message.contains("ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL") -> "Ya existe una cuenta con este correo utilizando otro método de acceso."
            message.contains("ERROR_EMAIL_ALREADY_IN_USE") || message.contains("already in use") -> "Ya existe una cuenta registrada con este correo electrónico."
            message.contains("ERROR_USER_DISABLED") -> "Esta cuenta ha sido deshabilitada."
            message.contains("ERROR_USER_NOT_FOUND") -> "No existe ninguna cuenta registrada con este correo."
            message.contains("ERROR_WEAK_PASSWORD") || message.contains("at least 6 characters") -> "La contraseña debe tener al menos 6 caracteres."
            message.contains("network error") || message.contains("NETWORK_ERROR") -> "No hay conexión a internet para autenticar. Comprueba tu red."
            else -> exception.localizedMessage ?: "Ocurrió un error en la autenticación. Inténtalo de nuevo."
        }
    }
}
