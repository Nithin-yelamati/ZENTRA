# Security Policy

ZENTRA controls cameras, files and a PC, so security bugs are treated as top priority.

## Reporting
Please **don't open a public issue**. Use GitHub's private vulnerability reporting ("Security" tab → "Report a vulnerability") with steps to reproduce. You'll get an acknowledgement within 7 days.

## Design commitments
* No unauthenticated control, file or camera endpoints. Only discovery and pairing are reachable before pairing.
* Pairing needs code confirmation on both devices. Sharing a Wi-Fi network never grants trust.
* Nothing is exposed to the internet by default, and ZENTRA never asks you to port-forward.
* The phone can only trigger apps and macros that the PC owner allowlisted. There is no shell execution.
* The camera and microphone are never used without Android's permission and a visible indicator.

See [docs/security/THREAT_MODEL.md](docs/security/THREAT_MODEL.md).

## Supported versions
None yet. ZENTRA is pre-release.
