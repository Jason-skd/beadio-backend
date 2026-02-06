package api

sealed interface GeneralResponse<T> {
    val message: String?
    val data: T?
}