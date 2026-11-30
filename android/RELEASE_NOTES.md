B Cash 1.81.0 (installs over 1.80.0, shows as an in-app update on 1.73.0 and newer).

Safety hardening for remote parser rules: a rule can never be applied to OTP, promo, failed or non-money messages (hard gates the rules cannot override); the matcher stops after a step limit so a heavy pattern cannot stall SMS handling; rules must be 6-200 chars, contain a fixed word, and nested repeats or lookaround are rejected by the server and the app.
Synthetic tests cover OTP, promo, failed, non-money messages and a normal wallet message. Not tested on a real phone.
