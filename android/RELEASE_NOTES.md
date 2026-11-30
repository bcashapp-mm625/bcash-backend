B Cash 1.82.0 (installs over 1.81.0, shows as an in-app update on 1.73.0 and newer).

Fix: the same SMS was recorded twice. The live receiver saved a message with the time it arrived, and the inbox import saved the same message with the SMS time, so the duplicate check missed it. Now the same sender and text within 10 minutes counts once (live receiver and import are serialized so they cannot race).
Cleanup: on first open, existing duplicates are merged automatically (the oldest copy stays, manual entries are never touched).
Five new unit tests for the merge rules. Not tested on a real phone.
