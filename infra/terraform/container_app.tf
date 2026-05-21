# User-Assigned Managed Identity that the Container App uses to access
# Key Vault, ACR, and Blob Storage. No long-lived secrets anywhere.
resource "azurerm_user_assigned_identity" "catalog_wi" {
  name                = local.catalog_wi_name
  location            = azurerm_resource_group.rg.location
  resource_group_name = azurerm_resource_group.rg.name
  tags                = local.tags
}

# Container App Environment — the equivalent of an AKS cluster but fully managed.
resource "azurerm_container_app_environment" "cae" {
  name                       = local.ca_env_name
  location                   = azurerm_resource_group.rg.location
  resource_group_name        = azurerm_resource_group.rg.name
  log_analytics_workspace_id = azurerm_log_analytics_workspace.law.id
  tags                       = local.tags
}

# The actual Container App that runs catalog-ingestion-service.
resource "azurerm_container_app" "app" {
  name                         = local.ca_app_name
  resource_group_name          = azurerm_resource_group.rg.name
  container_app_environment_id = azurerm_container_app_environment.cae.id
  revision_mode                = "Single"
  tags                         = local.tags

  identity {
    type         = "UserAssigned"
    identity_ids = [azurerm_user_assigned_identity.catalog_wi.id]
  }

  registry {
    server   = azurerm_container_registry.acr.login_server
    identity = azurerm_user_assigned_identity.catalog_wi.id
  }

  ingress {
    external_enabled           = true
    target_port                = 8080
    allow_insecure_connections = false
    transport                  = "auto"

    traffic_weight {
      latest_revision = true
      percentage      = 100
    }
  }

  template {
    min_replicas = var.container_min_replicas
    max_replicas = var.container_max_replicas

    container {
      name   = "app"
      image  = var.container_image
      cpu    = 1.0
      memory = "2Gi"

      # Spring Boot reads these directly. Secrets reference Container App
      # secrets (defined below) which in turn pull from Key Vault.
      env {
        name        = "SPRING_DATASOURCE_URL"
        secret_name = "spring-datasource-url"
      }
      env {
        name        = "SPRING_DATASOURCE_USERNAME"
        secret_name = "spring-datasource-username"
      }
      env {
        name        = "SPRING_DATASOURCE_PASSWORD"
        secret_name = "spring-datasource-password"
      }
      env {
        name        = "APPLICATIONINSIGHTS_CONNECTION_STRING"
        secret_name = "applicationinsights-connection-string"
      }
      env {
        name  = "AZURE_STORAGE_ACCOUNT_NAME"
        value = azurerm_storage_account.blob.name
      }
      # T-020: enables the /demo/scenarios trigger API. Bound to Spring's
      # `app.poc-mode` via relaxed binding in application.yml. Demo env only —
      # production deployments must leave this unset (false default).
      env {
        name  = "APP_POC_MODE"
        value = "true"
      }

      liveness_probe {
        transport = "HTTP"
        port      = 8080
        path      = "/actuator/health/liveness"

        initial_delay           = 60
        interval_seconds        = 15
        failure_count_threshold = 3
      }

      readiness_probe {
        transport = "HTTP"
        port      = 8080
        path      = "/actuator/health/readiness"

        interval_seconds        = 10
        failure_count_threshold = 3
      }
    }
  }

  # Secrets pulled from Key Vault via the managed identity. No values
  # are stored in Terraform state or the Container App config.
  secret {
    name                = "spring-datasource-url"
    identity            = azurerm_user_assigned_identity.catalog_wi.id
    key_vault_secret_id = azurerm_key_vault_secret.spring_datasource_url.id
  }
  secret {
    name                = "spring-datasource-username"
    identity            = azurerm_user_assigned_identity.catalog_wi.id
    key_vault_secret_id = azurerm_key_vault_secret.spring_datasource_username.id
  }
  secret {
    name                = "spring-datasource-password"
    identity            = azurerm_user_assigned_identity.catalog_wi.id
    key_vault_secret_id = azurerm_key_vault_secret.spring_datasource_password.id
  }
  secret {
    name                = "applicationinsights-connection-string"
    identity            = azurerm_user_assigned_identity.catalog_wi.id
    key_vault_secret_id = azurerm_key_vault_secret.appinsights_connection_string.id
  }

  # The image is updated by CI on every merge — ignore drift on it.
  lifecycle {
    ignore_changes = [
      template[0].container[0].image,
    ]
  }
}
