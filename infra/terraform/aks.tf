data "azurerm_client_config" "current" {}

resource "azurerm_kubernetes_cluster" "aks" {
  name                = local.aks_name
  location            = azurerm_resource_group.rg.location
  resource_group_name = azurerm_resource_group.rg.name
  dns_prefix          = "aisre-${local.suffix}"
  kubernetes_version  = var.aks_kubernetes_version
  tags                = local.tags

  default_node_pool {
    name           = "system"
    node_count     = var.aks_node_count
    vm_size        = var.aks_node_vm_size
    vnet_subnet_id = azurerm_subnet.aks_nodes.id
    os_disk_size_gb = 128
    os_disk_type    = "Managed"

    auto_scaling_enabled = true
    min_count            = var.aks_node_min_count
    max_count            = var.aks_node_max_count

    upgrade_settings {
      max_surge = "10%"
    }
  }

  identity {
    type = "SystemAssigned"
  }

  network_profile {
    network_plugin    = "azure"
    network_plugin_mode = "overlay"
    pod_cidr          = var.snet_aks_pods_prefix
    service_cidr      = "10.1.0.0/16"
    dns_service_ip    = "10.1.0.10"
    outbound_type     = "userAssignedNATGateway"
  }

  # Workload Identity + OIDC — required for Key Vault and Blob access without long-lived keys.
  workload_identity_enabled = true
  oidc_issuer_enabled       = true

  # AGIC add-on: manages App Gateway routing rules from within the cluster.
  ingress_application_gateway {
    gateway_id = azurerm_application_gateway.appgw.id
  }

  depends_on = [
    azurerm_subnet_nat_gateway_association.aks_nodes_nat,
    azurerm_application_gateway.appgw,
  ]
}

# ─── Workload Identity for catalog-ingestion-service ──────────────────────────

resource "azurerm_user_assigned_identity" "catalog_wi" {
  name                = "aisre-catalog-wi-${local.suffix}"
  location            = azurerm_resource_group.rg.location
  resource_group_name = azurerm_resource_group.rg.name
  tags                = local.tags
}

# Federated credential: AKS service account → User-Assigned Managed Identity.
resource "azurerm_federated_identity_credential" "catalog_wi_k8s" {
  name                = "aisre-catalog-fedcred"
  resource_group_name = azurerm_resource_group.rg.name
  audience            = ["api://AzureADTokenExchange"]
  issuer              = azurerm_kubernetes_cluster.aks.oidc_issuer_url
  parent_id           = azurerm_user_assigned_identity.catalog_wi.id
  subject             = "system:serviceaccount:${var.aks_namespace}:catalog-ingestion-service"
}

# AKS cluster identity needs Contributor on the node subnet for AGIC to manage App Gateway.
resource "azurerm_role_assignment" "aks_identity_rg_contrib" {
  scope                = azurerm_resource_group.rg.id
  role_definition_name = "Contributor"
  principal_id         = azurerm_kubernetes_cluster.aks.identity[0].principal_id
}

# AGIC managed identity needs Contributor on App Gateway to write routing rules.
resource "azurerm_role_assignment" "agic_appgw_contrib" {
  scope                = azurerm_application_gateway.appgw.id
  role_definition_name = "Contributor"
  principal_id         = azurerm_kubernetes_cluster.aks.ingress_application_gateway[0].ingress_application_gateway_identity[0].object_id
}

resource "azurerm_role_assignment" "agic_rg_reader" {
  scope                = azurerm_resource_group.rg.id
  role_definition_name = "Reader"
  principal_id         = azurerm_kubernetes_cluster.aks.ingress_application_gateway[0].ingress_application_gateway_identity[0].object_id
}
