package com.example

import com.example.core.MoneyMath
import com.example.core.PasswordHasher
import com.example.core.QtyMath
import com.example.core.Sha256
import com.example.data.local.entities.ProductEntity
import com.example.data.remote.ApiClientFactory
import com.example.ui.StockInDraftItem
import org.junit.Assert.*
import org.junit.Test

class SmartStockLogicTest {

    @Test
    fun stockInCalculation_addsCurrentAndNewQuantityExactly() {
        val product = ProductEntity(
            id = "p1",
            name = "Cooking Oil 5L",
            sku = "OIL-5L",
            categoryId = "cat",
            unitId = "unit",
            currentPurchasePriceMinor = 52000L, // 520.00
            currentRetailPriceMinor = 60000L,   // 600.00
            currentStockScaled = QtyMath.fromWhole(100)
        )
        val draft = StockInDraftItem(
            product = product,
            addedQtyText = "50",
            newPurchasePriceText = "520",
            newRetailPriceText = "650"
        )
        assertEquals(QtyMath.fromWhole(150), draft.updatedTotalStockScaled)
        assertFalse(draft.willUpdatePurchasePrice)
        assertTrue(draft.willUpdateRetailPrice)
        assertEquals(2600000L, draft.lineTotalMinor) // 50 * 520.00 = 26,000.00
    }

    @Test
    fun moneyMath_handlesFractionalQuantitiesWithoutFloatDrift() {
        val qty = QtyMath.parseToScaled("2.5")!!
        val unitPrice = MoneyMath.parseToMinor("12.34")!!
        val total = MoneyMath.lineTotalMinor(qty, unitPrice)
        assertEquals(3085L, total) // 2.5 * 12.34 = 30.85 exactly
    }

    @Test
    fun moneyMath_convertsCurrenciesCorrectly() {
        val usd = 1000L // $10.00
        val rate = 7000L // 70.00 AFN per USD
        val afn = MoneyMath.convertCurrency(usd, "USD", "AFN", rate)
        assertEquals(70000L, afn) // 700.00 AFN
        val back = MoneyMath.convertCurrency(afn, "AFN", "USD", rate)
        assertEquals(usd, back)
    }

    @Test
    fun passwordHasher_verifiesCorrectAndRejectsWrong() {
        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hash("StrongPass#123", salt)
        assertTrue(PasswordHasher.verify("StrongPass#123", salt, hash))
        assertFalse(PasswordHasher.verify("WrongPass", salt, hash))
    }

    @Test
    fun sha256Checksum_isDeterministic() {
        val a = Sha256.hex("smartstock-backup-test")
        val b = Sha256.hex("smartstock-backup-test")
        assertEquals(64, a.length)
        assertEquals(a, b)
    }

    @Test
    fun apiUrlValidator_allowsHttpsAndRejectsHttp() {
        assertTrue(ApiClientFactory.isValidHttpsServerUrl("https://api.smartstock.af"))
        assertFalse(ApiClientFactory.isValidHttpsServerUrl("http://api.smartstock.af"))
        assertFalse(ApiClientFactory.isValidHttpsServerUrl("https://169.254.169.254/latest"))
    }
}
