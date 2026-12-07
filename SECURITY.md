# Security Policy

Do not disclose vulnerabilities publicly in an issue. Use GitHub private vulnerability reporting if enabled, or contact the repository owner privately.

Security expectations:
- Enforce tenant isolation and least-privilege authorization server-side.
- Never commit secrets, tokens, private keys, production credentials or personal data.
- Encrypt sensitive data in transit and at rest.
- Audit privileged actions and material shift lifecycle changes.
- Minimize worker personal information and define retention/deletion controls.
- Treat model output and integration payloads as untrusted input.
- Use synthetic data in development and tests.
