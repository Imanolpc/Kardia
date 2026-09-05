package imanolpc.kardia.core.auth

data class UserSession(
    val uid: String,
    val email: String?,
    val displayName: String?,
    val photoUrl: String?,
    val isAnonymous: Boolean = false
) {
    val initials: String
        get() {
            if (!displayName.isNullOrBlank()) {
                val parts = displayName.trim().split(" ")
                if (parts.size >= 2) {
                    return "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
                }
                return displayName.trim().take(2).uppercase()
            }
            if (!email.isNullOrBlank()) {
                return email.take(2).uppercase()
            }
            return "U"
        }
}
