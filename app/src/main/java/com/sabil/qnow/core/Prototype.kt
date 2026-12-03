package com.sabil.qnow.core

/**
 * Feature switches for the prototypes.
 *
 * Version 1 is the main app (barbers, salons, beauty parlours). **Prototype version 2** adds more
 * kinds of service: henna / mehndi artists, manicure & pedicure, bridal & makeup, and artisans.
 * To omit prototype version 2, set [V2] to false: those kinds disappear from sign-up, the map
 * filters and the shop lists (and `node bots.mjs remove-v2` removes their bot shops).
 */
object Prototype {
    const val V2 = true
}
