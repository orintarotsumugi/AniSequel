package com.anisequel.ui.format

/**
 * [count] with the noun it counts, agreeing in number.
 *
 * A count interpolated into a fixed plural ("$count titles") reads "1 titles" on
 * exactly the account a reader is most likely to be looking at - a new one - and
 * by the time this was written the mistake had been spelled out by hand in seven
 * screens, each with its own idea of which counts were worth guarding.
 * `ProfileStatsTab` writes the rule down: "a count interpolated into a fixed
 * plural is a sentence that only reads correctly for the accounts nobody looks
 * at." One spelling of the rule is one place to get it right.
 *
 * The number is deliberately ungrouped: every caller here prints a count of a
 * few digits, and a grouping separator would need a locale - the argument
 * `StudioSections` already makes for the one chip that does group.
 */
internal fun counted(count: Int, singular: String, plural: String = singular + "s"): String =
    if (count == 1) "1 $singular" else "$count $plural"

/**
 * Only the agreeing noun, for a caller that formats its own number.
 *
 * The favourites chip groups its digits through the observable locale, so
 * handing it a pre-built "3 favourites" would lose the grouping on every count
 * but one.
 */
internal fun noun(count: Int, singular: String, plural: String = singular + "s"): String =
    if (count == 1) singular else plural
