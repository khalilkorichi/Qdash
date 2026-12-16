package com.qdash.domain.model

sealed class AiFailureException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class NetworkFailure(message: String, cause: Throwable? = null) : AiFailureException(message, cause)
    class AuthFailure(
        message: String,
        val providerName: String = "",
        val httpCode: Int = 401,
        cause: Throwable? = null
    ) : AiFailureException(message, cause)
    class RateLimitFailure(
        message: String,
        val httpCode: Int = 429,
        val isBillingIssue: Boolean = false,
        cause: Throwable? = null
    ) : AiFailureException(message, cause)
    class ConfigurationFailure(
        message: String,
        val providerName: String = "",
        cause: Throwable? = null
    ) : AiFailureException(message, cause)
    class AiServiceFailure(
        message: String,
        cause: Throwable? = null,
        val httpCode: Int? = null
    ) : AiFailureException(message, cause) {
        constructor(message: String, cause: Throwable?) : this(message, cause, null)
    }
}
