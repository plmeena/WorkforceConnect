# Shared PostgreSQL server (WorkAnyTime + Personal Assistant)

WorkAnyTime remains the owner of the PostgreSQL 17 container and its existing
\`workforceconnect-postgres-data\` volume. Personal Assistant connects to a
separate database on that server; application data is not mixed.

## Safety rules

- Back up the existing WorkAnyTime database before changing the image.
- The replacement image is \`pgvector/pgvector:pg17\`, which remains on PostgreSQL
  major version 17 and adds the pgvector extension files.
- Keep the host binding at \`127.0.0.1:5432\`. Do not expose port 5432 through
  Cloudflare Tunnel, router forwarding, or a public interface.
- Never run \`docker compose down -v\`; it can delete the named database volume.
- Do not put the Personal Assistant database password in Git.

## One-time Mac mini setup

Run from the WorkforceConnect repository root.

1. Back up WorkAnyTime:

   \`\`\`bash
   docker exec workforceconnect-postgres pg_dump -U workforceconnect -d workforceconnect -Fc > "$HOME/workforceconnect-before-shared-pgvector.dump"
   \`\`\`

2. Create the shared Docker network (safe to run once):

   \`\`\`bash
   docker network create wat-shared-data 2>/dev/null || true
   \`\`\`

3. Pull the PostgreSQL 17 pgvector image and recreate only the database container:

   \`\`\`bash
   docker compose -f infrastructure/docker-compose.yml pull postgres
   docker compose -f infrastructure/docker-compose.yml up -d postgres
   \`\`\`

   The compose file keeps the existing \`workforceconnect-postgres-data\`
   volume. Confirm that the existing WorkAnyTime data is present before
   proceeding:

   \`\`\`bash
   docker exec workforceconnect-postgres psql -U workforceconnect -d workforceconnect -c "SELECT current_database(), version();"
   docker exec workforceconnect-postgres psql -U workforceconnect -d workforceconnect -c "\\dt"
   \`\`\`

4. Create the isolated Personal Assistant login and database. Open an interactive
   PostgreSQL session:

   \`\`\`bash
   docker exec -it workforceconnect-postgres psql -U workforceconnect -d postgres
   \`\`\`

   Then run these commands inside \`psql\`:

   \`\`\`sql
   CREATE ROLE familyai LOGIN;
   \\password familyai
   CREATE DATABASE familyai OWNER familyai;
   \\connect familyai
   CREATE EXTENSION IF NOT EXISTS vector;
   GRANT ALL ON SCHEMA public TO familyai;
   \\q
   \`\`\`

   The \`\\password\` command prompts for a password without placing it in
   shell history. Save that password in the Personal Assistant local \`.env\`
   file only.

5. Verify the extension and database:

   \`\`\`bash
   docker exec workforceconnect-postgres psql -U workforceconnect -d familyai -c "SELECT current_database(), extname FROM pg_extension WHERE extname = 'vector';"
   \`\`\`

## Connection strings

- Personal Assistant running directly on the Mac:
  \`jdbc:postgresql://localhost:5432/familyai\`
- An application container attached to Docker network \`wat-shared-data\`:
  \`jdbc:postgresql://workforceconnect-postgres:5432/familyai\`

Use database/user \`familyai\` and the separately generated password. Do not
reuse the WorkAnyTime database user.

## Rollback

If the new image has an issue, stop the database container and restore the
previous \`postgres:17\` image in the compose file, then recreate the container
using the same named volume. Do not delete the volume. Keep the backup until
both applications have passed their database checks.
