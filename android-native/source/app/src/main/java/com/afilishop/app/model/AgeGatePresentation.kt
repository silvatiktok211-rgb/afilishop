package com.afilishop.app.model

/** Loading a snapshot is not evidence of a missing birth date or an age review. */
fun loadedAgeCheckState(snapshot: AgeAssuranceRow?): AgeCheckState =
    snapshot?.let { AgeCheckState.from(it) } ?: AgeCheckState.CHECKING

/** Presentation only: feature authorization must still use the server permissions. */
fun shouldPresentAgeGate(
    state: AgeCheckState,
    gateRequired: Boolean,
    wasVisible: Boolean,
): Boolean = gateRequired && (state != AgeCheckState.CHECKING || wasVisible)
