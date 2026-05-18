resource "azurerm_key_vault" "kv" {
  name                        = local.keyvault_name
  location                    = azurerm_resource_group.rg.location
  resource_group_name         = azurerm_resource_group.rg.name
  tenant_id                   = data.azurerm_client_config.current.tenant_id
  sku_name                    = "standard"
  enable_rbac_authorization   = false
  soft_delete_retention_days  = 7
  purge_protection_enabled    = false
  tags                        = local.tags
}

# Terraform runner (your local CLI identity) needs full access to write secrets.
resource "azurerm_key_vault_access_policy" "terraform_admin" {
  key_vault_id = azurerm_key_vault.kv.id
  tenant_id    = data.azurerm_client_config.current.tenant_id
  object_id    = data.azurerm_client_config.current.object_id

  secret_permissions = ["Get", "List", "Set", "Delete", "Purge", "Recover"]
}

# Workload Identity gets read-only access for CSI Secret Store pod mounts.
resource "azurerm_key_vault_access_policy" "catalog_wi" {
  key_vault_id = azurerm_key_vault.kv.id
  tenant_id    = data.azurerm_client_config.current.tenant_id
  object_id    = azurerm_user_assigned_identity.catalog_wi.principal_id

  secret_permissions = ["Get", "List"]
}

# App Insights connection string is written after the App Insights resource is created.
resource "azurerm_key_vault_secret" "appinsights_connection_string" {
  name         = "applicationinsights-connection-string"
  value        = azurerm_application_insights.ai.connection_string
  key_vault_id = azurerm_key_vault.kv.id

  depends_on = [azurerm_key_vault_access_policy.terraform_admin]
}
