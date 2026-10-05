package com.afilishop.app.age

import android.app.Activity

/**
 * Debug APKs still exercise the real production age-verification path.
 * FakeAgeVerificationProvider remains available to debug/unit tests, but is not
 * wired into the running app and can never grant backend access by itself.
 */
fun createAgeVerificationProvider(activity: Activity): AgeVerificationProvider =
    GooglePlayAgeVerificationProvider(activity)
