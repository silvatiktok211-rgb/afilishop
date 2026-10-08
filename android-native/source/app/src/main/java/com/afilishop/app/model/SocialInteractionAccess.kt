package com.afilishop.app.model

/** Preview access is restricted to the existing administrator flag; production keeps age assurance. */
internal fun socialInteractionAllowed(ageAllowed: Boolean, isAdmin: Boolean, internalAdminPreview: Boolean): Boolean =
    ageAllowed || (internalAdminPreview && isAdmin)

