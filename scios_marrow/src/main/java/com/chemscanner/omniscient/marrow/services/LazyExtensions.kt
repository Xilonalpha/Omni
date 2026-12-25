package com.chemscanner.omniscient.marrow.services

import dagger.Lazy

fun <T> Lazy<T>.getOrNull(): T? = try {
    get()
} catch (e: Throwable) {
    null
}
