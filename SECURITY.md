# Security policy

## Supported versions

Only the latest release receives security fixes.

## Reporting a vulnerability

Please do not open a public issue for a vulnerability. Use the repository's "Report a vulnerability" button (Security tab, private vulnerability reporting). Include what you found, how to reproduce it and the version you tested. You will get an answer within a few days.

## Scope

The known limits of the design are documented in `docs/adr/012-security-hardening.md` (one shared admin token, TLS terminated in front of the services, per-instance lockout state). They are not vulnerabilities, but suggestions to improve them are welcome as regular issues.
