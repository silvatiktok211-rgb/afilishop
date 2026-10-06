package com.afilishop.app.security

import android.app.Activity

private object PreviewStartupSecurityVerifier : StartupSecurityVerifier {
    override suspend fun verify(): StartupSecurityResult = StartupSecurityResult.Allowed
}

fun createStartupSecurityVerifier(activity: Activity): StartupSecurityVerifier =
    PreviewStartupSecurityVerifier
