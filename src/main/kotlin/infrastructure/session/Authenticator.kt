package infrastructure.session

interface Authenticator : AutoCloseable {
    fun authenticate(): Result<String>
}