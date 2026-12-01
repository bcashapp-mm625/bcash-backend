B Cash 1.89.0

- Home wallet balances now move with your transactions. Each wallet shows its last official balance plus the movements after it, and the total follows. A real balance message or "تحديث الرصيد" puts it back on the official figure, and the time under each wallet name is the time of the last official balance.
- Admin app: two new screens. "مراجعة القواعد" shows each staged rule with how many samples it matches, how many conflict, and a safety check, then activates a set only after you confirm you reviewed it, or rejects it, or rolls back to the previous version. "أعلام مدعومة" edits two keys only: parser_rules_enabled and feed_interval_sec (15 to 300 seconds).
- The feed interval flag now does something. The app fetches admin notifications and the account's other-phone transactions at the interval the admin sets (15 to 300 seconds, default 15). The value is re-read from the server every 10 minutes and cached, so the service keeps its interval with no internet.

Still not delivered:
- Parser rules stay staged and off. Activating a set on the server only changes which rules phones receive; a rule still does not run on a phone until the local gate is opened there, and that gate stays closed by default. The parser_rules_enabled flag does not open it.
- The "السماح برسائل ما قبل التثبيت" (old_enabled) default is unchanged.
- Admin classification work does not flow back into the app. Pairing and access work is not in this release.

Limits:
- The estimated balance is only as good as the parsed transactions. A missed or duplicated transaction shifts it until the next official balance arrives, and it can show a negative number if movements exceed the last balance.
- None of this was tested on a real phone or against the live server with real data; the checks are unit tests on synthetic data plus renders of the admin screens.
- Exclusions stay on this phone only. They do not delete the copy on the server.
