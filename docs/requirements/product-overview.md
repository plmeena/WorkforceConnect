# Product Overview

## Problem
Hourly-work employers face variable demand, short-notice absences and fragmented staffing workflows. Workers often have availability that employers cannot easily discover. WorkforceConnect connects published staffing demand with worker skills and availability, then supports the shift lifecycle.

## Personas
- Organization administrator: tenant setup, locations, policies and access.
- Location manager: publishes demand, reviews candidates and manages shifts.
- Worker: maintains profile, skills, qualifications, availability and preferences; responds to offers.
- Operations/compliance user: reviews evidence, exceptions, audit events and metrics.
- Platform operator: tenant onboarding, platform health and controlled support access.

## Employer workflow
1. Create organization and locations.
2. Define roles, skills, shift templates and staffing policies.
3. Publish demand with location, time window, role, headcount, pay details and requirements.
4. Review eligible candidates and matching recommendations.
5. Send offers and track responses.
6. Confirm assignments, record attendance and approve time records.

## Worker workflow
1. Register and verify contact channels.
2. Maintain profile, skills, experience, qualifications and preferred locations.
3. Set recurring availability and one-time exceptions.
4. Discover opportunities or receive relevant offers.
5. Accept or decline offers.
6. View confirmed shifts and record attendance where enabled.

## MVP scope
- Multi-tenant organizations and locations
- Employer and worker onboarding
- Role and skill taxonomy
- Worker availability and exceptions
- Employer demand and shift publication
- Rule-based eligibility and explainable matching
- Offer, acceptance and cancellation lifecycle
- Notifications, audit history and basic dashboards

## Deferred
Payroll execution, complex multi-jurisdiction labor-law automation, healthcare production workflows, autonomous employment decisions and marketplace bidding are out of MVP scope.

## Core rules
- Demand specifies role, location, time window, headcount and requirements.
- Hard eligibility constraints must pass before ranking.
- Availability overlap, location, qualifications and employer policy are checked.
- Workers cannot be double-booked for overlapping confirmed shifts.
- Offers have explicit expiry and state transitions.
- Material decisions and shift changes are auditable.
- Private employee scheduling and external marketplace staffing are distinct operating modes with different policy, payroll and classification implications.

## Success metrics
Time-to-first-eligible-candidate, shift fill rate, time-to-fill, offer response/acceptance, repeat usage, cancellation/no-show rates, matching quality/fairness and support incidents.
