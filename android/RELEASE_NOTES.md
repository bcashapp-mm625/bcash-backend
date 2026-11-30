B Cash 1.86.0 build128, diagnostic correction draft, not a claim that historical duplicates are resolved.

Local-plus-server merging now retains server transaction cid and removes only the exact server echo of a local source record. Previously a changed/ differently formatted phone attribution could show the same source twice because filtering used phone equality. The merged source list feeds home count, totals, transactions, analytics and reconciliation consistently. Different source messages/timestamps remain separate. No saved rows are deleted or merged.

Includes 1.84 source-timestamp handling and network fixes. Existing local historical copies remain untouched and need user-reviewed resolution. Pairing/recovery draft is excluded. Tests do not establish the origin or installed version of the user's three displayed rows. Awaiting device metadata, no SMS content needed.

The existing in-app update card is also rechecked during normal account refresh, limited to once per minute in this build. Server release discovery can remain cached up to five minutes. Logged-in Home recreation with working internet is still required for older clients to discover this build; local-only mode skips checking. No all-user broadcast or background-push promise.
