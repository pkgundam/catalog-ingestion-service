variable "subscription_id" {
  description = "Azure subscription ID where all resources are provisioned."
  type        = string
}

variable "location" {
  description = "Azure region for all resources."
  type        = string
  default     = "eastus"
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

# ─── Networking ───────────────────────────────────────────────────────────────

variable "vnet_address_space" {
  description = "Address space for the VNet."
  type        = list(string)
  default     = ["10.0.0.0/16"]
}

variable "snet_appgw_prefix" {
  description = "CIDR for Application Gateway dedicated subnet."
  type        = string
  default     = "10.0.0.0/24"
}

variable "snet_aks_nodes_prefix" {
  description = "CIDR for AKS node VMs."
  type        = string
  default     = "10.0.1.0/24"
}

variable "snet_aks_pods_prefix" {
  description = "CIDR for AKS pod overlay (Azure CNI overlay)."
  type        = string
  default     = "10.0.2.0/22"
}

# ─── AKS ──────────────────────────────────────────────────────────────────────

variable "aks_kubernetes_version" {
  description = "Kubernetes version for the AKS cluster (e.g. '1.30')."
  type        = string
  default     = "1.30"
}

variable "aks_node_count" {
  description = "Initial node count for the system node pool."
  type        = number
  default     = 2
}

variable "aks_node_min_count" {
  description = "Minimum node count for cluster autoscaler."
  type        = number
  default     = 2
}

variable "aks_node_max_count" {
  description = "Maximum node count for cluster autoscaler."
  type        = number
  default     = 4
}

variable "aks_node_vm_size" {
  description = "VM size for AKS nodes."
  type        = string
  default     = "Standard_D2s_v3"
}

variable "aks_namespace" {
  description = "Kubernetes namespace that hosts the catalog-ingestion-service."
  type        = string
  default     = "aisre-demo"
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
