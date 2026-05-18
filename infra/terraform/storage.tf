resource "azurerm_storage_account" "blob" {
  name                     = local.storage_account_name
  location                 = azurerm_resource_group.rg.location
  resource_group_name      = azurerm_resource_group.rg.name
  account_tier             = "Standard"
  account_replication_type = "LRS"
  min_tls_version          = "TLS1_2"
  tags                     = local.tags
}

resource "azurerm_storage_container" "uploads" {
  name                  = "uploads"
  storage_account_id    = azurerm_storage_account.blob.id
  container_access_type = "private"
}

# Workload Identity gets Storage Blob Data Contributor — no connection string needed.
resource "azurerm_role_assignment" "catalog_blob_contrib" {
  scope                = azurerm_storage_account.blob.id
  role_definition_name = "Storage Blob Data Contributor"
  principal_id         = azurerm_user_assigned_identity.catalog_wi.principal_id
}
