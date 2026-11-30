package com.example.expenses

/** Android provides the sent and receipt timestamps of the SAME inbox row.
 * Accept either exact timestamp as an existing identity, never a time window. */
object SmsIdentity {
    fun timestamps(sent:Long,receipt:Long?):List<Long> = listOfNotNull(sent,receipt?.takeIf { it>0 }).distinct()
}
