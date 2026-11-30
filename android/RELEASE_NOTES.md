B Cash 1.83.0 (installs over 1.82.0, shows as an in-app update on 1.73.0 and newer).

Network resilience: when the internet or DNS drops for a moment (error "Unable to resolve host"), the app retries 3 times (after 1.5 and 4 seconds) before giving up, and the message is now clear: your data is saved on the phone, sync retries on its own, and the tip to set Private DNS to dns.google or switch network. Timeouts and refused connections also get clear messages.
Four new unit tests for the messages and backoff. Not tested on a real phone or on a network that blocks vercel.app.
