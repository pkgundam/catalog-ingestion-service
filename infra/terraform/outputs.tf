output "resource_group_name" {
  description = "Resource group that contains all demo resources."
  value       = azurerm_resource_group.rg.name
}

output "aks_cluster_name" {
  description = "AKS cluster name — use with `az aks get-credentials`."
  value       = azurerm_kubernetes_cluster.aks.name
}

output "acr_login_server" {
  description = "ACR login server URL — used as the image registry in k8s manifests."
  value       = azurerm_container_registry.acr.login_server
}

output "app_gateway_fqdn" {
  description = "Public FQDN for the Application Gateway — share this as the demo URL."
  value       = azurerm_public_ip.appgw.fqdn
}

output "postgres_fqdn" {
  description = "PostgreSQL Flexible Server FQDN."
  value       = azurerm_postgresql_flexible_server.postgres.fqdn
  sensitive   = false
}

output "keyvault_name" {
  description = "Key Vault name — referenced in SecretProviderClass."
  value       = azurerm_key_vault.kv.name
}

output "keyvault_tenant_id" {
  description = "Tenant ID for the Key Vault — referenced in SecretProviderClass."
  value       = data.azurerm_client_config.current.tenant_id
}

output "catalog_workload_identity_client_id" {
  description = "Client ID of the User-Assigned Managed Identity for the catalog service account."
  value       = azurerm_user_assigned_identity.catalog_wi.client_id
}

output "appinsights_instrumentation_key" {
  description = "App Insights instrumentation key (prefer connection string for new SDKs)."
  value       = azurerm_application_insights.ai.instrumentation_key
  sensitive   = true
}

output "github_actions_client_id" {
  description = "AAD application client ID — set as AZURE_CLIENT_ID in GitHub Actions."
  value       = azuread_application.github_actions.client_id
}

output "github_actions_tenant_id" {
  description = "Azure tenant ID — set as AZURE_TENANT_ID in GitHub Actions."
  value       = data.azurerm_client_config.current.tenant_id
}

output "github_actions_subscription_id" {
  description = "Azure subscription ID — set as AZURE_SUBSCRIPTION_ID in GitHub Actions."
  value       = var.subscription_id
}

output "storage_account_name" {
  description = "Blob Storage account name — used as AZURE_STORAGE_ACCOUNT_NAME in the deployment."
  value       = azurerm_storage_account.blob.name
}
