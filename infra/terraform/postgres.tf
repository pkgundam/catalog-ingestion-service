resource "azurerm_postgresql_flexible_server" "postgres" {
  name                          = local.postgres_server_name
  location                      = azurerm_resource_group.rg.location
  resource_group_name           = azurerm_resource_group.rg.name
  version                       = "16"
  administrator_login           = var.postgres_admin_login
  administrator_password        = var.postgres_admin_password
  storage_mb                    = 32768
  sku_name                      = "B_Standard_B2s"
  zone                          = "1"
  public_network_access_enabled = true
  tags                          = local.tags
}

resource "azurerm_postgresql_flexible_server_database" "catalog_db" {
  name      = var.postgres_db_name
  server_id = azurerm_postgresql_flexible_server.postgres.id
  collation = "en_US.utf8"
  charset   = "utf8"
}

# Allowlist extensions used by Flyway migrations (V4 uses pg_trgm for the
# product name trigram index). Azure Postgres requires explicit allowlisting
# via this server parameter — otherwise CREATE EXTENSION fails with SQLSTATE 0A000.
resource "azurerm_postgresql_flexible_server_configuration" "azure_extensions" {
  name      = "azure.extensions"
  server_id = azurerm_postgresql_flexible_server.postgres.id
  value     = "pg_trgm"
}

# Allow Container Apps to connect. Container Apps environment has a single
# static outbound IP — pin the firewall rule to it. The "allow-azure-services"
# rule (0.0.0.0/0.0.0.0) is too broad and unreliable for Container Apps
# outbound traffic in northeurope.
resource "azurerm_postgresql_flexible_server_firewall_rule" "allow_container_apps" {
  name             = "allow-container-apps"
  server_id        = azurerm_postgresql_flexible_server.postgres.id
  start_ip_address = azurerm_container_app_environment.cae.static_ip_address
  end_ip_address   = azurerm_container_app_environment.cae.static_ip_address
}

# Store the JDBC URL and credentials in Key Vault so the Container App
# reads them at startup via the managed identity.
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
