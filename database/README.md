# Database

Own schema definitions, migrations, indexes, retention policies and data dictionaries here.

Initial target: PostgreSQL. Model tenant ownership explicitly. Use UTC instants plus IANA time-zone identifiers for scheduling semantics, and define concurrency protections for overlapping assignments. Never store plaintext secrets or unnecessary sensitive worker data.
