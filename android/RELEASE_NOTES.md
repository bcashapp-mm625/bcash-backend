B Cash 1.80.0 (installs over 1.79.0, shows as an in-app update on 1.73.0 and newer).

Remote parser rules: the admin can add message-reading rules (regex, type, amount group, party group) from a new "قواعد" tab in the admin app. The user app downloads them when opened and uses them only when the built-in reader does not recognize a message. Server validates the rules (max 50).
Cleanup: removed calculators that duplicated existing ones (the 1.77.0 list repeated many), so the calculator list has no repeats now.
Not tested on a real phone. The admin tab was never used with a live admin login.
