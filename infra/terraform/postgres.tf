resource "azurerm_postgresql_flexible_server" "postgres" {
  name                   = local.postgres_server_name
  location               = azurerm_resource_group.rg.location
  resource_group_name    = azurerm_resource_group.rg.name
  version                = "16"
  administrator_login    = var.postgres_admin_login
  administrator_password = var.postgres_admin_password
  storage_mb             = 32768
  sku_name               = "B_Standard_B2s"
  zone                   = "1"
  tags                   = local.tags
}

resource "azurerm_postgresql_flexible_server_database" "catalog_db" {
  name      = var.postgres_db_name
  server_id = azurerm_postgresql_flexible_server.postgres.id
  collation = "en_US.utf8"
  charset   = "utf8"
}

# Allow traffic from the AKS node subnet.
resource "azurerm_postgresql_flexible_server_firewall_rule" "aks_nodes" {
  name             = "allow-aks-nodes"
  server_id        = azurerm_postgresql_flexible_server.postgres.id
  start_ip_address = cidrhost(var.snet_aks_nodes_prefix, 0)
  end_ip_address   = cidrhost(var.snet_aks_nodes_prefix, -1)
}

# Store the JDBC URL and credentials in Key Vault so pods read them at startup.
resource "azurerm_key_vault_secret" "spring_datasource_url" {
  name         = "spring-datasource-url"
  value        = "jdbc:postgresql://${azurerm_postgresql_flexible_server.postgres.fqdn}:5432/${var.postgres_db_name}?sslmode=require"
  key_vault_id = azurerm_key_vault.kv.id

  depends_on = [azurerm_key_vault_access_policy.terraform_admin]
}

resource "azurerm_key_vault_secret" "spring_datasource_username" {
  name         = "spring-datasource-username"
  value        = var.postgres_admin_login
  key_vault_id = azurerm_key_vault.kv.id

  depends_on = [azurerm_key_vault_access_policy.terraform_admin]
}

resource "azurerm_key_vault_secret" "spring_datasource_password" {
  name         = "spring-datasource-password"
  value        = var.postgres_admin_password
  key_vault_id = azurerm_key_vault.kv.id

  depends_on = [azurerm_key_vault_access_policy.terraform_admin]
}
