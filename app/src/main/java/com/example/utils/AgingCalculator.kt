package com.example.utils

import com.example.data.Debt
import com.example.data.Payment
import java.util.concurrent.TimeUnit

data class AgingBucket(val key: String, val label: String)

data class AgingBucketSummary(
    val bucket: AgingBucket,
    val totalUsd: Double,
    val totalIqd: Double,
    val count: Int
)

/**
 * Pure aging report: buckets outstanding credit ("لنا") debts by age:
 * 0–30, 31–60, 61–90 and more than 90 days.
 */
object AgingCalculator {

    private val DAY_MS = TimeUnit.DAYS.toMillis(1)

    val BUCKET_0_30 = AgingBucket("0_30", "0–30")
    val BUCKET_31_60 = AgingBucket("31_60", "31–60")
    val BUCKET_61_90 = AgingBucket("61_90", "61–90")
    val BUCKET_90_PLUS = AgingBucket("90_plus", "أكثر من 90")

    val buckets: List<AgingBucket> = listOf(BUCKET_0_30, BUCKET_31_60, BUCKET_61_90, BUCKET_90_PLUS)

    /** Whole days between the debt date and now (never negative). */
    fun daysSince(dateMs: Long, nowMs: Long): Int =
        ((nowMs - dateMs).coerceAtLeast(0L) / DAY_MS).toInt()

    fun bucketFor(days: Int): AgingBucket = when {
        days <= 30 -> BUCKET_0_30
        days <= 60 -> BUCKET_31_60
        days <= 90 -> BUCKET_61_90
        else -> BUCKET_90_PLUS
    }

    /**
     * Builds the four-bucket summary from active credit debts whose remaining
     * amount (amount − payments) is still positive.
     */
    fun buildReport(
        debts: List<Debt>,
        payments: List<Payment>,
        nowMs: Long = System.currentTimeMillis()
    ): List<AgingBucketSummary> {
        val paymentsByDebt = payments.groupBy { it.debtId }
        val usd = DoubleArray(buckets.size)
        val iqd = DoubleArray(buckets.size)
        val counts = IntArray(buckets.size)

        for (d in debts) {
            if (d.type != "credit") continue
            val paid = paymentsByDebt[d.id].orEmpty().sumOf { it.amount }
            val remaining = (d.amount - paid).coerceAtLeast(0.0)
            if (remaining <= 0.0) continue
            val idx = buckets.indexOf(bucketFor(daysSince(d.date, nowMs)))
            if (d.currency == "IQD") iqd[idx] += remaining else usd[idx] += remaining
            counts[idx]++
        }

        return buckets.mapIndexed { idx, bucket ->
            AgingBucketSummary(bucket, usd[idx], iqd[idx], counts[idx])
        }
    }
}
