package com.suprastudios.geostamp.security

import com.suprastudios.geostamp.BuildConfig

object ShieldBridge {
    private var loaded: Boolean = false

    init {
        loaded = try {
            System.loadLibrary("geostamp_shield")
            true
        } catch (_: Throwable) {
            false
        }
    }

    private external fun nativeAudit(): Int

    /**
     * Returns 0 when binary signature & runtime environment are clean.
     * In debug builds, non-signature flags are tolerated for local development.
     */
    fun auditFlags(): Int {
        if (!loaded) return if (BuildConfig.DEBUG) 0 else 1
        val flags = try {
            nativeAudit()
        } catch (_: Throwable) {
            1
        }
        return if (BuildConfig.DEBUG) (flags and 1) else flags
    }

    fun isTampered(): Boolean = (auditFlags() and 1) != 0
}
