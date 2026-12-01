B Cash 1.88.0

- Review decisions and balance: a message the app can't read no longer changes your balance before you decide. The balance is applied only after you choose, and a save that fails leaves nothing half-applied.
- Excluded rows no longer affect the tools and insights totals. Your backup/export still contains every row, excluded ones included.
- Remote parser rules now load from the correct API route, but they stay staged and off. No rule runs until a reviewed set is explicitly enabled on the phone.

Still not delivered: the admin flags tab has no working switch in the app yet, and admin classification work does not flow back into the app. Only two flag keys are understood (parser_rules_enabled, feed_interval_sec) and neither is wired to anything.

Limits: exclusions are saved on this phone only. They do not delete the copy on the server and do not clean up other devices or the account. Rows already uploaded stay on the server.
