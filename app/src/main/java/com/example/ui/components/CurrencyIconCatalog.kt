package com.example.ui.components

import androidx.annotation.DrawableRes
import com.example.R
import java.util.Locale

data class CurrencyVectorSpec(
    val canonicalCode: String,
    @DrawableRes val iconRes: Int,
    val opticalScale: Float,
    val fallbackSymbol: String
)

/**
 * Catálogo interno de logos vectorizados SVG (Android Vector Drawables) para las principales
 * monedas soportadas en TasasCUP. Conserva intactos los 3 recursos originales de CUP, MLC y Clásica
 * y proporciona escala óptica uniforme para todo el catálogo.
 */
object CurrencyIconCatalog {

    private val cupSpec = CurrencyVectorSpec("CUP", R.drawable.ic_currency_cup, 0.56f, "₱")
    private val mlcSpec = CurrencyVectorSpec("MLC", R.drawable.ic_currency_mlc, 0.58f, "$")
    private val clasicaSpec = CurrencyVectorSpec("CLA", R.drawable.ic_currency_clasica, 0.48f, "$")
    private val usdSpec = CurrencyVectorSpec("USD", R.drawable.ic_currency_usd, 0.56f, "$")
    private val eurSpec = CurrencyVectorSpec("EUR", R.drawable.ic_currency_eur, 0.56f, "€")
    private val gbpSpec = CurrencyVectorSpec("GBP", R.drawable.ic_currency_gbp, 0.56f, "£")
    private val zelleSpec = CurrencyVectorSpec("ZELLE", R.drawable.ic_currency_zelle, 0.54f, "Z")
    private val chfSpec = CurrencyVectorSpec("CHF", R.drawable.ic_currency_chf, 0.56f, "₣")
    private val rubSpec = CurrencyVectorSpec("RUB", R.drawable.ic_currency_rub, 0.56f, "₽")
    private val inrSpec = CurrencyVectorSpec("INR", R.drawable.ic_currency_inr, 0.56f, "₹")
    private val brlSpec = CurrencyVectorSpec("BRL", R.drawable.ic_currency_brl, 0.60f, "R$")
    private val cadSpec = CurrencyVectorSpec("CAD", R.drawable.ic_currency_cad, 0.56f, "$")
    private val mxnSpec = CurrencyVectorSpec("MXN", R.drawable.ic_currency_mxn, 0.56f, "₱")
    private val jpySpec = CurrencyVectorSpec("JPY", R.drawable.ic_currency_jpy, 0.56f, "¥")
    private val usdtSpec = CurrencyVectorSpec("USDT", R.drawable.ic_currency_usdt, 0.58f, "₮")
    private val btcSpec = CurrencyVectorSpec("BTC", R.drawable.ic_currency_btc, 0.56f, "₿")

    val allSpecs: List<CurrencyVectorSpec> = listOf(
        cupSpec,
        mlcSpec,
        clasicaSpec,
        usdSpec,
        eurSpec,
        gbpSpec,
        zelleSpec,
        chfSpec,
        rubSpec,
        inrSpec,
        brlSpec,
        cadSpec,
        mxnSpec,
        jpySpec,
        usdtSpec,
        btcSpec
    )

    fun resolve(code: String): CurrencyVectorSpec? = when (code.trim().uppercase(Locale.US)) {
        "CUP", "PESO", "PESO CUBANO" -> cupSpec
        "MLC" -> mlcSpec
        "CLA", "CLASICA", "CLÁSICA", "ECU" -> clasicaSpec
        "USD", "DOLAR", "DÓLAR", "DOLLAR", "US$", "AUD", "NZD", "SGD", "HKD", "TWD" -> usdSpec
        "EUR", "EURO" -> eurSpec
        "GBP", "LIBRA", "POUND" -> gbpSpec
        "ZELLE" -> zelleSpec
        "CHF", "FRANCO", "FRANCO SUIZO", "FRANC" -> chfSpec
        "RUB", "RUBLO", "RUBLE" -> rubSpec
        "INR", "RUPIA", "RUPEE" -> inrSpec
        "BRL", "REAL", "REAL BRASILEÑO" -> brlSpec
        "CAD" -> cadSpec
        "MXN", "DOP", "COP", "ARS", "CLP", "UYU", "PHP" -> mxnSpec
        "JPY", "CNY", "YEN", "YUAN", "RMB" -> jpySpec
        "USDT", "USDT_TRC20", "TETHER" -> usdtSpec
        "BTC", "BITCOIN" -> btcSpec
        else -> null
    }
}
