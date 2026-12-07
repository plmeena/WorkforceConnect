# Infrastructure

Terraform and deployment assets for AWS.

Planned structure: `aws/modules/` for reusable modules, `aws/environments/dev/` for environment composition, and `docker/` for local/service containers.

Use remote Terraform state with locking, least-privilege IAM, managed secrets, encryption, network segmentation and environment-specific configuration. Never commit credentials or state files.
