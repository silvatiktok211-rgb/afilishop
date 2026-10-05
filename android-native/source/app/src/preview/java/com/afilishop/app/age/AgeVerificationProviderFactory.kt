package com.afilishop.app.age

import android.app.Activity

/**
 * Preview behaves like production for age assurance; no fake bypass is packaged.
 */
fun createAgeVerificationProvider(activity: Activity): AgeVerificationProvider =
    GooglePlayAgeVerificationProvider(activity)
