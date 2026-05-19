variable "subscription_id" {
  description = "Azure subscription ID where all resources are provisioned."
  type        = string
}

variable "location" {
  description = "Azure region for all resources."
  type        = string
  default     = "northeurope"
}

variable "resource_group_name" {
  description = "Name of the resource group that holds all demo resources."
  type        = string
  default     = "aisre-rg-demo"
}

variable "environment" {
  description = "Environment tag applied to every resource."
  type        = string
  default     = "demo"
}

variable "project" {
  description = "Project tag applied to every resource."
  type        = string
  default     = "ai-sre"
}

# ─── PostgreSQL ───────────────────────────────────────────────────────────────

variable "postgres_admin_login" {
  description = "Administrator username for PostgreSQL Flexible Server."
  type        = string
  default     = "pgadmin"
}

variable "postgres_admin_password" {
  description = "Administrator password for PostgreSQL Flexible Server. Must meet Azure complexity requirements."
  type        = string
  sensitive   = true
}

variable "postgres_db_name" {
  description = "Name of the application database."
  type        = string
  default     = "catalog"
}

# ─── Container App ────────────────────────────────────────────────────────────

variable "container_image" {
  description = "Initial container image to deploy. CI will update this on each merge."
  type        = string
  default     = "mcr.microsoft.com/k8se/quickstart:latest"
}

variable "container_min_replicas" {
  description = "Minimum container replicas (0 = scale to zero)."
  type        = number
  default     = 1
}

variable "container_max_replicas" {
  description = "Maximum container replicas."
  type        = number
  default     = 3
}

# ─── GitHub Actions OIDC ──────────────────────────────────────────────────────

variable "github_org" {
  description = "GitHub organization or user that owns the repository."
  type        = string
}

variable "github_repo" {
  description = "GitHub repository name (without org prefix)."
  type        = string
  default     = "catalog-ingestion-service"
}

variable "github_branch" {
  description = "Branch that is permitted to trigger deployments via OIDC."
  type        = string
  default     = "main"
}
