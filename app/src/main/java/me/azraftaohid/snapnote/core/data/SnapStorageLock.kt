package me.azraftaohid.snapnote.core.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SnapStorageLock
    @Inject
    constructor() {
        private val mutex = Mutex()

        suspend fun <T> withLock(action: suspend () -> T): T = mutex.withLock { action() }
    }
