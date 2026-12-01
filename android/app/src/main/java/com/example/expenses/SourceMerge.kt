package com.example.expenses

/** Suppress only the server echo of the exact local source identity.
 * Never amount/party/time-window guessing, never deletion of saved rows. */
object SourceMerge {
    /** [allLocal] is every local row including user-excluded ones, so a remote echo of an excluded row cannot reappear. */
    fun merge(local:List<Tx>,remote:List<Api.RTx>,allLocal:List<Tx> = local):List<Tx> =
        (local+withoutLocalEchoes(remote,allLocal).map { Tx(-it.seq-1,it.amount,it.type,it.party,it.sender,"",it.ts,it.phone) }).sortedByDescending { it.date }
    fun withoutLocalEchoes(remote: List<Api.RTx>, local: List<Tx>): List<Api.RTx> {
        val ids=local.map { Api.cid(it) }.toHashSet()
        return remote.filter { it.cid.isBlank() || it.cid !in ids }
    }
}
