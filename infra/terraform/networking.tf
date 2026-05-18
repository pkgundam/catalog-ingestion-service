# ─── NAT Gateway (AKS node egress) ───────────────────────────────────────────

resource "azurerm_public_ip" "nat_pip" {
  name                = local.nat_pip_name
  location            = azurerm_resource_group.rg.location
  resource_group_name = azurerm_resource_group.rg.name
  allocation_method   = "Static"
  sku                 = "Standard"
  zones               = ["1"]
  tags                = local.tags
}

resource "azurerm_nat_gateway" "nat" {
  name                    = local.nat_gw_name
  location                = azurerm_resource_group.rg.location
  resource_group_name     = azurerm_resource_group.rg.name
  sku_name                = "Standard"
  idle_timeout_in_minutes = 10
  tags                    = local.tags
}

resource "azurerm_nat_gateway_public_ip_association" "nat_pip" {
  nat_gateway_id       = azurerm_nat_gateway.nat.id
  public_ip_address_id = azurerm_public_ip.nat_pip.id
}

# ─── VNet + subnets ───────────────────────────────────────────────────────────

resource "azurerm_virtual_network" "vnet" {
  name                = local.vnet_name
  location            = azurerm_resource_group.rg.location
  resource_group_name = azurerm_resource_group.rg.name
  address_space       = var.vnet_address_space
  tags                = local.tags
}

# Application Gateway requires its own dedicated subnet (Azure restriction).
resource "azurerm_subnet" "appgw" {
  name                 = "snet-appgw"
  resource_group_name  = azurerm_resource_group.rg.name
  virtual_network_name = azurerm_virtual_network.vnet.name
  address_prefixes     = [var.snet_appgw_prefix]
}

resource "azurerm_subnet" "aks_nodes" {
  name                 = "snet-aks-nodes"
  resource_group_name  = azurerm_resource_group.rg.name
  virtual_network_name = azurerm_virtual_network.vnet.name
  address_prefixes     = [var.snet_aks_nodes_prefix]

  service_endpoints = ["Microsoft.Sql", "Microsoft.Storage"]
}

resource "azurerm_subnet" "aks_pods" {
  name                 = "snet-aks-pods"
  resource_group_name  = azurerm_resource_group.rg.name
  virtual_network_name = azurerm_virtual_network.vnet.name
  address_prefixes     = [var.snet_aks_pods_prefix]
}

resource "azurerm_subnet_nat_gateway_association" "aks_nodes_nat" {
  subnet_id      = azurerm_subnet.aks_nodes.id
  nat_gateway_id = azurerm_nat_gateway.nat.id
}

# ─── Application Gateway (edge ingress) ───────────────────────────────────────

resource "azurerm_public_ip" "appgw" {
  name                = local.appgw_pip_name
  location            = azurerm_resource_group.rg.location
  resource_group_name = azurerm_resource_group.rg.name
  allocation_method   = "Static"
  sku                 = "Standard"
  domain_name_label   = "aisre-demo-${local.suffix}"
  tags                = local.tags
}

locals {
  # Application Gateway component name references — must be consistent.
  appgw_ip_config_name              = "appgw-ip-config"
  appgw_frontend_port_name          = "appgw-fe-port-80"
  appgw_frontend_ip_config_name     = "appgw-fe-ip-config"
  appgw_backend_pool_name           = "appgw-be-pool-aks"
  appgw_backend_http_settings_name  = "appgw-be-http-settings"
  appgw_http_listener_name          = "appgw-http-listener"
  appgw_request_routing_rule_name   = "appgw-routing-rule"
}

resource "azurerm_application_gateway" "appgw" {
  name                = local.appgw_name
  location            = azurerm_resource_group.rg.location
  resource_group_name = azurerm_resource_group.rg.name
  tags                = local.tags

  sku {
    name     = "Standard_v2"
    tier     = "Standard_v2"
    capacity = 1
  }

  gateway_ip_configuration {
    name      = local.appgw_ip_config_name
    subnet_id = azurerm_subnet.appgw.id
  }

  frontend_port {
    name = local.appgw_frontend_port_name
    port = 80
  }

  frontend_ip_configuration {
    name                 = local.appgw_frontend_ip_config_name
    public_ip_address_id = azurerm_public_ip.appgw.id
  }

  backend_address_pool {
    name = local.appgw_backend_pool_name
  }

  backend_http_settings {
    name                  = local.appgw_backend_http_settings_name
    cookie_based_affinity = "Disabled"
    port                  = 80
    protocol              = "Http"
    request_timeout       = 60
  }

  http_listener {
    name                           = local.appgw_http_listener_name
    frontend_ip_configuration_name = local.appgw_frontend_ip_config_name
    frontend_port_name             = local.appgw_frontend_port_name
    protocol                       = "Http"
  }

  request_routing_rule {
    name                       = local.appgw_request_routing_rule_name
    priority                   = 100
    rule_type                  = "Basic"
    http_listener_name         = local.appgw_http_listener_name
    backend_address_pool_name  = local.appgw_backend_pool_name
    backend_http_settings_name = local.appgw_backend_http_settings_name
  }

  # AGIC manages backend pool membership and health probe rules after initial apply.
  # Ignore those fields to avoid Terraform drift fighting with AGIC.
  lifecycle {
    ignore_changes = [
      tags["ingress-for-aks-cluster-name"],
      backend_address_pool,
      backend_http_settings,
      http_listener,
      probe,
      request_routing_rule,
      redirect_configuration,
      url_path_map,
    ]
  }
}
