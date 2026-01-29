package infrastructure.session

fun interface Authenticator {
    fun authenticate(channel: String): Result<String>
}