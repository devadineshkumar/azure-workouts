# Azure Web App Deployment

This project is configured as a Spring Boot app for Azure App Service.

## What is included

- Azure-friendly server binding in `src/main/resources/application.properties`
- Executable JAR packaging via Spring Boot Maven plugin
- Health endpoints via Spring Boot Actuator
- GitHub Actions workflow at `.github/workflows/azure-webapp.yml`

## Required GitHub configuration

Set these in your repository:

- Repository variable: `AZURE_WEBAPP_NAME`
- Repository secret: `AZURE_WEBAPP_PUBLISH_PROFILE`

### How to get publish profile

1. Open your Azure Web App in the Azure portal.
2. Go to **Overview** and select **Get publish profile**.
3. Copy the downloaded XML content into GitHub secret `AZURE_WEBAPP_PUBLISH_PROFILE`.

## Deploy

Any push to `main` or `master` triggers deployment.
You can also run it manually from **Actions** using `workflow_dispatch`.

## Local run

```powershell
 
```

App endpoints:

- `/`
- `/hello`
- `/actuator/health`

