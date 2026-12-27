package imanolpc.kardia.ui.auth

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import imanolpc.kardia.core.auth.AuthRepository
import imanolpc.kardia.core.auth.GoogleAuthHelper
import imanolpc.kardia.core.auth.UserSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AuthMode {
    LOGIN,
    REGISTER
}

class AuthViewModel(
    application: Application
) : AndroidViewModel(application) {

    val authRepository: AuthRepository = AuthRepository()

    val currentUser: StateFlow<UserSession?> = authRepository.authStateFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = authRepository.currentSession
        )

    private val _authMode = MutableStateFlow(AuthMode.LOGIN)
    val authMode: StateFlow<AuthMode> = _authMode.asStateFlow()

    private val _email = MutableStateFlow("")
    val email: StateFlow<String> = _email.asStateFlow()

    private val _password = MutableStateFlow("")
    val password: StateFlow<String> = _password.asStateFlow()

    private val _displayName = MutableStateFlow("")
    val displayName: StateFlow<String> = _displayName.asStateFlow()

    private val _confirmPassword = MutableStateFlow("")
    val confirmPassword: StateFlow<String> = _confirmPassword.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _successMessage = MutableStateFlow<String?>(null)
    val successMessage: StateFlow<String?> = _successMessage.asStateFlow()

    fun setAuthMode(mode: AuthMode) {
        _authMode.value = mode
        clearMessages()
    }

    fun onEmailChanged(value: String) {
        _email.value = value
        clearMessages()
    }

    fun onPasswordChanged(value: String) {
        _password.value = value
        clearMessages()
    }

    fun onDisplayNameChanged(value: String) {
        _displayName.value = value
        clearMessages()
    }

    fun onConfirmPasswordChanged(value: String) {
        _confirmPassword.value = value
        clearMessages()
    }

    fun clearMessages() {
        _errorMessage.value = null
        _successMessage.value = null
    }

    fun submitEmailAuth() {
        val currentEmail = _email.value.trim()
        val currentPassword = _password.value

        if (currentEmail.isBlank() || !android.util.Patterns.EMAIL_ADDRESS.matcher(currentEmail).matches()) {
            _errorMessage.value = "Por favor, introduce un correo electrónico válido."
            return
        }

        if (currentPassword.length < 6) {
            _errorMessage.value = "La contraseña debe tener al menos 6 caracteres."
            return
        }

        if (_authMode.value == AuthMode.REGISTER) {
            if (_displayName.value.isBlank()) {
                _errorMessage.value = "Por favor, introduce tu nombre o apodo."
                return
            }
            if (currentPassword != _confirmPassword.value) {
                _errorMessage.value = "Las contraseñas no coinciden."
                return
            }

            // Registro
            viewModelScope.launch {
                _isLoading.value = true
                _errorMessage.value = null
                val result = authRepository.signUpWithEmail(currentEmail, currentPassword, _displayName.value)
                _isLoading.value = false
                result.onFailure {
                    _errorMessage.value = it.message
                }
            }
        } else {
            // Login
            viewModelScope.launch {
                _isLoading.value = true
                _errorMessage.value = null
                val result = authRepository.signInWithEmail(currentEmail, currentPassword)
                _isLoading.value = false
                result.onFailure {
                    _errorMessage.value = it.message
                }
            }
        }
    }

    fun loginWithGoogle(context: Context) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null

            val tokenResult = GoogleAuthHelper.getGoogleIdToken(context)
            tokenResult.onSuccess { idToken ->
                val authResult = authRepository.signInWithGoogleCredential(idToken)
                _isLoading.value = false
                authResult.onFailure {
                    _errorMessage.value = it.message
                }
            }.onFailure {
                _isLoading.value = false
                _errorMessage.value = it.message
            }
        }
    }

    fun sendPasswordReset() {
        val currentEmail = _email.value.trim()
        if (currentEmail.isBlank() || !android.util.Patterns.EMAIL_ADDRESS.matcher(currentEmail).matches()) {
            _errorMessage.value = "Introduce tu correo para restablecer la contraseña."
            return
        }

        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            val result = authRepository.sendPasswordReset(currentEmail)
            _isLoading.value = false
            result.onSuccess {
                _successMessage.value = "Se ha enviado un enlace de recuperación a tu correo."
            }.onFailure {
                _errorMessage.value = it.message
            }
        }
    }

    fun deleteAccount(onSuccess: () -> Unit = {}, onError: (String) -> Unit = {}) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            val result = authRepository.deleteAccount()
            _isLoading.value = false
            result.onSuccess {
                signOut()
                onSuccess()
            }.onFailure {
                val msg = it.message ?: "No se pudo eliminar la cuenta."
                _errorMessage.value = msg
                onError(msg)
            }
        }
    }

    fun signOut() {
        authRepository.signOut()
        _email.value = ""
        _password.value = ""
        _confirmPassword.value = ""
        _displayName.value = ""
        clearMessages()
    }
}
