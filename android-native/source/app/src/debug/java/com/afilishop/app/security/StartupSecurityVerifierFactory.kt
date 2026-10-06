package com.afilishop.app.security

import android.app.Activity

private object DebugStartupSecurityVerifier : StartupSecurityVerifier {
    override suspend fun verify(): StartupSecurityResult = StartupSecurityResult.Allowed
}

fun createStartupSecurityVerifier(activity: Activity): StartupSecurityVerifier =
    DebugStartupSecurityVerifier
