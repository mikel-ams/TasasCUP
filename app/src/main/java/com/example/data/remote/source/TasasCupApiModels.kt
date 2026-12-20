package com.example.data.remote.source

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TasasCupHealthResponse(
    val success: Boolean = false,
    val service: String? = null,
    val version: String? = null
)

@Serializable
data class TasasCupStatusResponse(
    val success: Boolean = false,
    val version: String? = null,
    val source: String? = null,
    val status: String? = null,
    val lastSuccessfulFetch: String? = null,
    val lastAttempt: String? = null,
    val lastError: String? = null,
    val ageSeconds: Long? = null,
    val stale: Boolean = false,
    val refreshInterval: Int? = null,
    val staleAfter: Int? = null
)

@Serializable
data class TasasCupRatesResponse(
    val success: Boolean = false,
    val version: String? = null,
    val source: String? = null,
    val status: String? = null,
    val lastSuccessfulFetch: String? = null,
    val lastAttempt: String? = null,
    val lastError: String? = null,
    val ageSeconds: Long? = null,
    val stale: Boolean = false,
    val refreshInterval: Int? = null,
    val staleAfter: Int? = null,
    val base: String? = null,
    val unit: String? = null,
    val rates: Map<String, Double> = emptyMap(),
    val details: List<TasasCupRateDetailDto> = emptyList(),
    val provider: TasasCupProviderDto? = null
)

@Serializable
data class TasasCupRateDetailDto(
    val moneda: String? = null,
    val nombre: String? = null,
    val tipo: String? = null,
    val valor: Double? = null,
    val calculo: String? = null
)

@Serializable
data class TasasCupProviderDto(
    val fecha: String? = null,
    val hora: String? = null,
    @SerialName("zona_horaria")
    val zonaHoraria: String? = null,
    val ventana: TasasCupWindowDto? = null,
    @SerialName("minimo_ofertas")
    val minimoOfertas: Int? = null
)

@Serializable
data class TasasCupWindowDto(
    val desde: String? = null,
    val hasta: String? = null
)

@Serializable
data class TasasCupHistoryResponse(
    val success: Boolean = false,
    val version: String? = null,
    val source: String? = null,
    @SerialName("zona_horaria")
    val zonaHoraria: String? = null,
    val days: Int? = null,
    val availableDays: Int? = null,
    val lastProviderSync: String? = null,
    val lastDailySnapshot: String? = null,
    val status: String? = null,
    val stale: Boolean = false,
    val lastError: String? = null,
    val currencies: List<TasasCupHistoryCurrencyDto> = emptyList()
)

@Serializable
data class TasasCupHistoryCurrencyDto(
    val moneda: String? = null,
    val nombre: String? = null,
    val tipo: String? = null,
    val dias: List<TasasCupHistoryDayDto> = emptyList()
)

@Serializable
data class TasasCupHistoryDayDto(
    val fecha: String? = null,
    val valor: Double? = null,
    val calculo: String? = null,
    val mediana: Double? = null
)

@Serializable
data class TasasCupFormalResponse(
    @SerialName("fecha_consulta")
    val fechaConsulta: String? = null,
    val instituciones: List<TasasCupFormalInstitutionDto> = emptyList()
)

@Serializable
data class TasasCupFormalInstitutionDto(
    val nombre: String? = null,
    val modalidad: String? = null,
    val fecha: String? = null,
    val tasas: Map<String, TasasCupFormalPairDto> = emptyMap()
)

@Serializable
data class TasasCupFormalPairDto(
    val compra: Double? = null,
    val venta: Double? = null
)
