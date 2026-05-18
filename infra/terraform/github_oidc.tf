data "azuread_client_config" "current" {}

# AAD application that represents the GitHub Actions deployment identity.
resource "azuread_application" "github_actions" {
  display_name = "aisre-github-actions-${local.suffix}"
}

resource "azuread_service_principal" "github_actions" {
  client_id = azuread_application.github_actions.client_id
}

# Federated credential trusts GitHub Actions OIDC tokens for the configured
# org/repo/branch — no long-lived client secret is created or stored.
resource "azuread_application_federated_identity_credential" "github_actions_main" {
  application_id = azuread_application.github_actions.id
  display_name   = "github-actions-${var.github_repo}-main"
  audiences      = ["api://AzureADTokenExchange"]
  issuer         = "https://token.actions.githubusercontent.com"
  subject        = "repo:${var.github_org}/${var.github_repo}:ref:refs/heads/${var.github_branch}"
}

# AcrPush — GitHub Actions builds and pushes images.
resource "azurerm_role_assignment" "github_acr_push" {
  scope                = azurerm_container_registry.acr.id
  role_definition_name = "AcrPush"
  principal_id         = azuread_service_principal.github_actions.object_id
}

# AKS Cluster User — GitHub Actions runs kubectl / helm against the cluster.
resource "azurerm_role_assignment" "github_aks_user" {
  scope                = azurerm_kubernetes_cluster.aks.id
  role_definition_name = "Azure Kubernetes Service Cluster User Role"
  principal_id         = azuread_service_principal.github_actions.object_id
}
