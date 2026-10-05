package com.afilishop.app.age

import android.app.Activity

fun createAgeVerificationProvider(activity: Activity): AgeVerificationProvider =
    GooglePlayAgeVerificationProvider(activity)
