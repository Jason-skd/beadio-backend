package api

sealed interface ExceptionResponse<T> : GeneralResponse<T> {
    val exceptionType: ExceptionType
}