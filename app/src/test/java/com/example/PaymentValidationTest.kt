package com.example

import com.example.utils.PaymentError
import com.example.utils.parseDecimalInput
import com.example.utils.validatePaymentInput
import org.junit.Assert.assertEquals
import org.junit.Test

class PaymentValidationTest {

    @Test
    fun `empty or whitespace amount is rejected as empty`() {
        assertEquals(PaymentError.EMPTY, validatePaymentInput("", 300.0).error)
        assertEquals(PaymentError.EMPTY, validatePaymentInput("   ", 300.0).error)
    }

    @Test
    fun `zero and negative amounts are rejected`() {
        assertEquals(PaymentError.NOT_POSITIVE, validatePaymentInput("0", 300.0).error)
        assertEquals(PaymentError.INVALID, validatePaymentInput("-5", 300.0).error)
    }

    @Test
    fun `amount greater than remaining is rejected`() {
        val result = validatePaymentInput("301", 300.0)
        assertEquals(PaymentError.EXCEEDS_REMAINING, result.error)
        assertEquals(null, result.amount)
    }

    @Test
    fun `valid decimal amount is parsed`() {
        val result = validatePaymentInput("100.5", 300.0)
        assertEquals(null, result.error)
        assertEquals(100.5, result.amount!!, 0.0)
    }

    @Test
    fun `arabic indic digits and separators are normalized`() {
        assertEquals(100.0, validatePaymentInput("١٠٠", 300.0).amount!!, 0.0)
        assertEquals(1500.5, validatePaymentInput("١٬٥٠٠٫٥", 2000.0).amount!!, 0.0)
        assertEquals(1234.0, validatePaymentInput("1,234", 2000.0).amount!!, 0.0)
    }

    @Test
    fun `malformed numbers are rejected without crashing`() {
        assertEquals(PaymentError.INVALID, validatePaymentInput("1.2.3", 300.0).error)
        assertEquals(PaymentError.INVALID, validatePaymentInput("abc", 300.0).error)
    }

    @Test
    fun `decimal input parser accepts arabic digits and separators`() {
        assertEquals(1500.5, parseDecimalInput("١٬٥٠٠٫٥")!!, 0.0)
        assertEquals(1234.0, parseDecimalInput("1,234")!!, 0.0)
        assertEquals(250.0, parseDecimalInput(" 250 ")!!, 0.0)
        assertEquals(null, parseDecimalInput("abc"))
        assertEquals(null, parseDecimalInput(""))
        assertEquals(null, parseDecimalInput("1.2.3"))
    }
}
