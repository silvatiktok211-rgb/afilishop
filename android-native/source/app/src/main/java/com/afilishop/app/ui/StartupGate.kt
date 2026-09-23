package com.afilishop.app.ui

/** Tracks the content actually presented, rejecting callbacks from an older Home. */
internal class StartupGate<T> {
    var sessionResolved = false
    var home: T? = null
    private var presentedHome: T? = null
    private var route = "home"
    private var presentedRoute: String? = null

    fun routeChanged(value: String) {
        if (value.isBlank() || value == route) return
        route = value
        presentedRoute = null
        if (value == "home") presentedHome = null
    }

    fun homePresented(value: T) {
        if (value == home) presentedHome = value
    }

    fun secondaryRoutePresented(value: String) {
        if (value != "home" && value == route) presentedRoute = value
    }

    val ready: Boolean
        get() = sessionResolved && if (route == "home") {
            home != null && presentedHome == home
        } else {
            presentedRoute == route
        }
}
