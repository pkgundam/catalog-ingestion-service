resource "random_string" "suffix" {
  length  = 4
  upper   = false
  special = false
}

locals {
  suffix = random_string.suffix.result

  rg_name              = var.resource_group_name
  acr_name             = "aisreacr${local.suffix}"
  ca_env_name          = "aisre-cae-${local.suffix}"
  ca_app_name          = "catalog-ingestion-service"
  postgres_server_name = "aisre-pg-${local.suffix}"
  storage_account_name = "aisreblob${local.suffix}"
  keyvault_name        = "aisre-kv-${local.suffix}"
  law_name             = "aisre-law-${local.suffix}"
  appinsights_name     = "aisre-ai-${local.suffix}"
  catalog_wi_name      = "aisre-catalog-wi-${local.suffix}"

  tags = {
    project     = var.project
    environment = var.environment
    managed-by  = "terraform"
  }
}

resource "azurerm_resource_group" "rg" {
  name     = local.rg_name
  location = var.location
  tags     = local.tags
}

data "azurerm_client_config" "current" {}
