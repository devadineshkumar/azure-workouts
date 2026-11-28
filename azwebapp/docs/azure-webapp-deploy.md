# Azure App Service Deployment (JAR)

This guide captures a repeatable set of commands to deploy the local JAR to Azure Web App (Linux, Java 17).

## Prerequisites

- Azure CLI installed (`az`)
- Access to an Azure subscription
- JAR built locally at:
  - `D:\workouts\az-204-azwebapp\azwebapp\target\certificate-integrationtest-1.0-SNAPSHOT.jar`

## Checklist

- [ ] Sign in and select subscription
- [ ] Create resource group
- [ ] Create Linux App Service plan
- [ ] Create Java web app
- [ ] Configure startup command
- [ ] Deploy JAR
- [ ] Enable and tail logs

## Deploy Commands (PowerShell)

```powershell
# 1) Variables (update values)
$RG="rg-azwebapp-demo"
$LOC="eastus"
$PLAN="asp-azwebapp-demo"
$APP="azwebapp-demo-2026"   # Must be globally unique
$JAR="D:\workouts\az-204-azwebapp\azwebapp\target\certificate-integrationtest-1.0-SNAPSHOT.jar"

# 2) Login and subscription
az login
az account set --subscription "<your-subscription-id-or-name>"

# 3) Create infra
az group create --name $RG --location $LOC
az appservice plan create --name $PLAN --resource-group $RG --is-linux --sku B1
az webapp create --resource-group $RG --plan $PLAN --name $APP --runtime "JAVA|17-java17"

# 4) Startup command (for executable Spring Boot jar)
az webapp config set --resource-group $RG --name $APP --startup-file "java -jar /home/site/wwwroot/app.jar"

# 5) Deploy jar to target path
az webapp deploy --resource-group $RG --name $APP --src-path $JAR --type jar --target-path /home/site/wwwroot/app.jar

# 6) Enable and stream logs
az webapp log config --name $APP --resource-group $RG --application-logging filesystem --level information
az webapp log tail --name $APP --resource-group $RG
```

## Optional App Settings

Use environment variables for profile/secrets/config rather than hardcoding values.

```powershell
az webapp config appsettings set `
  --resource-group $RG `
  --name $APP `
  --settings "SERVER_PORT=80" "SPRING_PROFILES_ACTIVE=prod"
```

## Verification

- App URL: `https://<app-name>.azurewebsites.net/`
- Health (if enabled): `https://<app-name>.azurewebsites.net/actuator/health`

## Troubleshooting

- If startup fails, verify:
  - startup command is exactly `java -jar /home/site/wwwroot/app.jar`
  - deployed file exists at `/home/site/wwwroot/app.jar`
  - app settings are present and valid
- Tail logs again:

```powershell
az webapp log tail --name $APP --resource-group $RG
```

## Cleanup (Optional)

```powershell
az group delete --name $RG --yes --no-wait
```

