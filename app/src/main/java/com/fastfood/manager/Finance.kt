package com.fastfood.manager

import java.util.Locale

/** Règles de calcul pures (sans Android), testées unitairement. */
object Finance {
    /** Formate un montant entier en FCFA avec espaces comme séparateur de milliers. */
    fun formatMoney(v: Long): String = String.format(Locale.US, "%,d", v).replace(',', ' ') + " FCFA"

    fun lineTotal(unitPrice: Long, qty: Int): Long {
        require(unitPrice >= 0 && qty > 0) { "Montant ou quantité invalide" }
        return Math.multiplyExact(unitPrice, qty.toLong())
    }

    fun canSell(stock: Int, qty: Int): Boolean = qty > 0 && stock >= qty

    /** Marge brute = chiffre d'affaires − coût des marchandises vendues. */
    fun grossProfit(revenue: Long, cogs: Long): Long = revenue - cogs

    /** Mouvement de stock réellement applicable : le stock ne descend jamais sous zéro. */
    fun appliedStockDelta(current: Int, requested: Int): Int =
        if (requested >= 0) requested else -minOf(current, -requested)

    /** Marge en pourcentage du prix de vente, null si le prix est nul. */
    fun marginPercent(price: Long, cost: Long): Double? =
        if (price <= 0) null else (price - cost) * 100.0 / price
}
