package com.sentinelatlas.app.core

/** A feed value plus whether it came from the on-disk cache and when it was captured. */
data class Loaded<T>(
    val data: T,
    val fromCache: Boolean,
    val updatedMillis: Long
)
