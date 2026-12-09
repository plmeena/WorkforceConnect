-- LOCAL DEVELOPMENT ONLY: creates synthetic marketplace workers for eligibility testing.
-- Safe to rerun: replaces skills and recurring availability for these demo identities only.
BEGIN;

CREATE TEMP TABLE wc_demo_workers (
    subject VARCHAR(255) PRIMARY KEY,
    email VARCHAR(320) NOT NULL,
    given_name VARCHAR(100) NOT NULL,
    family_name VARCHAR(100) NOT NULL,
    marketplace_visible BOOLEAN NOT NULL,
    server_proficiency VARCHAR(20) NOT NULL,
    customer_service_proficiency VARCHAR(20) NOT NULL,
    availability_start TIME NOT NULL,
    availability_end TIME NOT NULL
);

INSERT INTO wc_demo_workers VALUES
('demo-worker-ava',   'ava.garcia.demo@workforceconnect.local',   'Ava',   'Garcia', TRUE,  'ADVANCED',     'ADVANCED',     '15:00', '23:00'),
('demo-worker-noah',  'noah.patel.demo@workforceconnect.local',  'Noah',  'Patel',  TRUE,  'INTERMEDIATE', 'INTERMEDIATE', '16:00', '22:00'),
('demo-worker-mia',   'mia.chen.demo@workforceconnect.local',    'Mia',   'Chen',   TRUE,  'BEGINNER',     'ADVANCED',     '15:00', '23:00'),
('demo-worker-liam',  'liam.brooks.demo@workforceconnect.local', 'Liam',  'Brooks', TRUE,  'EXPERT',       'INTERMEDIATE', '16:00', '20:00');

INSERT INTO platform_users (oidc_issuer, oidc_subject, email, display_name, status)
SELECT 'urn:workforceconnect:demo', subject, email,
       given_name || ' ' || family_name, 'ACTIVE'
FROM wc_demo_workers
ON CONFLICT (oidc_issuer, oidc_subject) DO UPDATE
SET email = EXCLUDED.email,
    display_name = EXCLUDED.display_name,
    status = 'ACTIVE',
    updated_at = now();

INSERT INTO worker_profiles (
    user_id, given_name, family_name, home_postal_code,
    preferred_travel_distance_km, status, marketplace_visible
)
SELECT u.id, d.given_name, d.family_name, '75009', 25, 'ACTIVE', d.marketplace_visible
FROM wc_demo_workers d
JOIN platform_users u
  ON u.oidc_issuer = 'urn:workforceconnect:demo'
 AND u.oidc_subject = d.subject
ON CONFLICT (user_id) DO UPDATE
SET given_name = EXCLUDED.given_name,
    family_name = EXCLUDED.family_name,
    home_postal_code = EXCLUDED.home_postal_code,
    preferred_travel_distance_km = EXCLUDED.preferred_travel_distance_km,
    status = 'ACTIVE',
    marketplace_visible = EXCLUDED.marketplace_visible,
    updated_at = now();

-- Reset only demo workers' skills and weekly availability so reruns are deterministic.
DELETE FROM worker_skills ws
USING worker_profiles wp, platform_users u, wc_demo_workers d
WHERE ws.worker_id = wp.id
  AND wp.user_id = u.id
  AND u.oidc_issuer = 'urn:workforceconnect:demo'
  AND u.oidc_subject = d.subject;

DELETE FROM worker_availability_rules ar
USING worker_profiles wp, platform_users u, wc_demo_workers d
WHERE ar.worker_id = wp.id
  AND wp.user_id = u.id
  AND u.oidc_issuer = 'urn:workforceconnect:demo'
  AND u.oidc_subject = d.subject;

INSERT INTO worker_skills (worker_id, skill_id, proficiency, verification_status)
SELECT wp.id, s.id, d.server_proficiency, 'SELF_DECLARED'
FROM wc_demo_workers d
JOIN platform_users u
  ON u.oidc_issuer = 'urn:workforceconnect:demo' AND u.oidc_subject = d.subject
JOIN worker_profiles wp ON wp.user_id = u.id
JOIN skills s ON s.code = 'SERVER' AND s.status = 'ACTIVE';

INSERT INTO worker_skills (worker_id, skill_id, proficiency, verification_status)
SELECT wp.id, s.id, d.customer_service_proficiency, 'SELF_DECLARED'
FROM wc_demo_workers d
JOIN platform_users u
  ON u.oidc_issuer = 'urn:workforceconnect:demo' AND u.oidc_subject = d.subject
JOIN worker_profiles wp ON wp.user_id = u.id
JOIN skills s ON s.code = 'CUSTOMER_SERVICE' AND s.status = 'ACTIVE';

-- ISO weekday 5 = Friday. The recurring rule remains valid for future Fridays.
INSERT INTO worker_availability_rules (
    worker_id, iso_weekday, start_time, end_time, timezone, effective_from, effective_until, status
)
SELECT wp.id, 5, d.availability_start, d.availability_end,
       'America/Chicago', current_date - 7, NULL, 'ACTIVE'
FROM wc_demo_workers d
JOIN platform_users u
  ON u.oidc_issuer = 'urn:workforceconnect:demo' AND u.oidc_subject = d.subject
JOIN worker_profiles wp ON wp.user_id = u.id;

COMMIT;

SELECT wp.given_name || ' ' || wp.family_name AS worker,
       wp.marketplace_visible,
       string_agg(s.code || ':' || ws.proficiency, ', ' ORDER BY s.code) AS skills,
       to_char(ar.start_time, 'HH12:MI AM') || ' - ' || to_char(ar.end_time, 'HH12:MI AM') AS friday_availability,
       ar.timezone
FROM worker_profiles wp
JOIN platform_users u ON u.id = wp.user_id
JOIN wc_demo_workers d ON d.subject = u.oidc_subject
LEFT JOIN worker_skills ws ON ws.worker_id = wp.id
LEFT JOIN skills s ON s.id = ws.skill_id
LEFT JOIN worker_availability_rules ar ON ar.worker_id = wp.id AND ar.iso_weekday = 5
WHERE u.oidc_issuer = 'urn:workforceconnect:demo'
GROUP BY wp.id, wp.given_name, wp.family_name, wp.marketplace_visible, ar.start_time, ar.end_time, ar.timezone
ORDER BY wp.given_name;
