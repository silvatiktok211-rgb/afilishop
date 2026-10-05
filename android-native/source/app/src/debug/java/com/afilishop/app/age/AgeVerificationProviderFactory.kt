package com.afilishop.app.age

import android.app.Activity

/**
 * Debug builds deliberately use a fake so local development does not depend on
 * Play Store account state. This file is not part of release/preview APKs.
 */
fun createAgeVerificationProvider(activity: Activity): AgeVerificationProvider =
    FakeAgeVerificationProvider(adult = true)
