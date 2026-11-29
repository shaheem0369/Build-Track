package com.shaheem.buildtrack.domain

object EvidenceLimits {
    // Decimal 5 MB, matched by the Edge Function and evidence reservation SQL.
    const val MAX_BYTES = 5_000_000L
}
