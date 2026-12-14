# Security

Report vulnerabilities privately through GitHub: **Security → Report a vulnerability** on this repository. Do not open a public issue for them.

Platypus has no network code of its own and no telemetry. It only lists update sites (`channels.json`); each plug-in is installed from its own site and is covered by its own policy. Treat a change to `channels.json` as security-relevant: it decides where the code comes from.
