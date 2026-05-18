# 4-char random suffix keeps globally-unique names short and collision-free.
resource "random_string" "suffix" {
  length  = 4
  upper   = false
  special = false
}

locals {
  suffix = random_string.suffix.result

  # Resource names
  rg_name              = var.resource_group_name
  vnet_name            = "aisre-vnet-${local.suffix}"
  aks_name             = "aisre-aks-${local.suffix}"
  acr_name             = "aisreacr${local.suffix}"
  appgw_name           = "aisre-appgw-${local.suffix}"
  appgw_pip_name       = "aisre-appgw-pip-${local.suffix}"
  postgres_server_name = "aisre-pg-${local.suffix}"
  storage_account_name = "aisreblob${local.suffix}"
  keyvault_name        = "aisre-kv-${local.suffix}"
  law_name             = "aisre-law-${local.suffix}"
  appinsights_name     = "aisre-ai-${local.suffix}"
  nat_pip_name         = "aisre-nat-pip-${local.suffix}"
  nat_gw_name          = "aisre-nat-${local.suffix}"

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
