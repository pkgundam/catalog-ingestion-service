output "resource_group_name" {
  description = "Resource group that contains all demo resources."
  value       = azurerm_resource_group.rg.name
}

output "container_app_fqdn" {
  description = "Public HTTPS FQDN for the Container App — share this as the demo URL."
  value       = "https://${azurerm_container_app.app.latest_revision_fqdn}"
}

output "container_app_name" {
  description = "Container App name — used by CI to update the image."
  value       = azurerm_container_app.app.name
}

output "acr_login_server" {
  description = "ACR login server URL — used as the image registry."
  value       = azurerm_container_registry.acr.login_server
}

output "postgres_fqdn" {
  description = "PostgreSQL Flexible Server FQDN."
  value       = azurerm_postgresql_flexible_server.postgres.fqdn
}

output "keyvault_name" {
  description = "Key Vault name."
  value       = azurerm_key_vault.kv.name
}

output "storage_account_name" {
  description = "Blob Storage account name."
  value       = azurerm_storage_account.blob.name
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
