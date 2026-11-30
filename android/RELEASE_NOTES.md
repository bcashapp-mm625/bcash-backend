B Cash 1.84.0, build 126. Minimal corrective build, same signing key. Supersedes withdrawn 1.82.0/1.83.0.

Future duplicate protection: the receiver uses the SMS sent timestamp, and inbox import uses Android date_sent when available, so they identify the same source message instead of using processing time. Insertion is serialized. Only exact sender, text and source timestamp matches are rejected. Real identical transfers with different timestamps remain separate. If an Android device omits date_sent, inbox import falls back to receipt time and a mismatch can still occur.

No historical records are automatically deleted or merged. Existing possible duplicates require separate review. This cannot restore any data deleted by older builds.

Includes DNS/connection retries and clearer network messages. No new pairing or historical-delete UI in this release. Pairing work is deferred until visual/device testing is possible.

Unit tests cover exact duplicates and preservation of distinct transfers. Not run on the user's phone or blocked network. No claim of complete offline delivery or verified phone-number ownership.
