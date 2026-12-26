package com.thomaswiebe.jellytune.core

/** Debug-only auto-login payload shared by Android intent extras and iOS launch args. */
data class DebugLogin(val server: String, val user: String, val pass: String)
