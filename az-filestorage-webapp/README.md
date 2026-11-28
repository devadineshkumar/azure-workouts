# Azure Files web application

Spring Boot / Java 21 example for browsing an existing Azure file share, searching the current directory, uploading multiple files and downloading files. The dashboard requests share usage and quota from Azure Files. It uses a VM managed identity, not a storage account key.

## Prerequisites

- Java 21, Maven 3.9+, an existing Azure Storage account and file share, and network access to the Azure Files HTTPS endpoint (including private endpoint/DNS configuration if applicable).
- An Azure VM with a system-assigned or user-assigned managed identity.
- Assign the managed identity **Storage File Data Privileged Contributor** at the narrowest practical share scope for file and directory operations. This is a powerful backup-intent role: it bypasses file/directory ACLs and can read, write, delete and change permissions. Anyone who signs into this app receives that identity's access through this app. Allow time for role propagation.
- The dashboard also calls Get Share Properties and Get Share Stats. These share-level OAuth operations require a recent Azure Files REST API and may require additional share-level permissions beyond file data permissions; if access is denied the dashboard displays an error while the file browser remains available. Consult [Azure Files OAuth authorization](https://learn.microsoft.com/en-us/azure/storage/files/authorize-oauth-rest) and [REST API permissions](https://learn.microsoft.com/en-us/rest/api/storageservices/authorize-with-azure-active-directory).

Example role assignment, using Azure CLI and an existing system-assigned identity:

```bash
PRINCIPAL_ID=$(az vm show --resource-group "$VM_RG" --name "$VM_NAME" --query identity.principalId -o tsv)
SCOPE="/subscriptions/$SUBSCRIPTION_ID/resourceGroups/$STORAGE_RG/providers/Microsoft.Storage/storageAccounts/$STORAGE_ACCOUNT/fileServices/default/fileshares/$SHARE_NAME"
az role assignment create --assignee-object-id "$PRINCIPAL_ID" --assignee-principal-type ServicePrincipal \
  --role "Storage File Data Privileged Contributor" --scope "$SCOPE"
```

The local login is **not Microsoft Entra sign-in**. It does not identify a user's Entra tenant or give per-user Azure permissions. The managed identity belongs to the VM's tenant; all Azure requests use that identity. For user-specific tenant authorization, the application would need a separate Entra sign-in design.

## Configure and run on the VM

Create a UTF-8 file named `password` in the home directory of the OS account running the application. Do not commit it. The example values below must be replaced with a unique, strong username and password. Values cannot start or end with whitespace or contain newlines.

```text
username:replace-with-username
password:replace-with-strong-password
```

The file contains plaintext credentials. Restrict its ownership and permissions (`chmod 600 "$HOME/password"` on Linux), protect backups, and rotate it by replacing the file. The application reads it on each login. `APP_CREDENTIALS_FILE` overrides the path. For production, prefer a secret manager and hashed credentials; this file format is intended for a learning example.

Set environment variables and start the application:

```bash
export AZURE_STORAGE_ACCOUNT="yourstorageaccount"
export AZURE_STORAGE_SHARE="your-file-share"
# Only for a user-assigned managed identity:
# export AZURE_MANAGED_IDENTITY_CLIENT_ID="client-id"
mvn test
mvn spring-boot:run
```

Open `http://localhost:8080` on the VM. For remote use, terminate TLS at a trusted reverse proxy and set `SERVER_SERVLET_SESSION_COOKIE_SECURE=true` so the session cookie is HTTPS-only. Restrict network access and apply login rate limiting at the proxy; this demo has no built-in lockout. Do not expose plaintext HTTP login on a public network.

Each successful login creates a new session with a maximum lifetime of 15 minutes. Server-side inactivity expires the session after 10 minutes; the browser sends activity updates during interaction and signs out when idle. Expiry is enforced server-side on the next request even if JavaScript is unavailable. The password itself is reusable, not a one-time password. Signing out uses a CSRF-protected POST.

The browser opens directories and searches names in the current directory, not recursively. Uploads are limited to 100 MB each and 500 MB per request; each uploaded filename receives a UUID prefix to avoid overwriting existing files. If a batch fails, completed files remain and the message reports their count; incomplete files are removed where possible. Downloads are served as attachments. Usage reported by Azure may be delayed or rounded depending on the share/API.

## Tests and limitations

Run `mvn test`. Unit/web tests use mock storage and synthetic test credentials; they do not prove access to a real Azure share. To verify the end-to-end integration, deploy to a VM with the identity and role above, then upload, search, download and compare a test file. Check the server logs if an operation fails. Review the share's firewall, tenant, RBAC and API permissions for authorization errors.

This example has one shared local account, no malware scanning, no audit trail per Entra user, and no built-in rate limiting. Treat uploaded files as untrusted. Size limits and other Spring Boot properties can be configured through environment variables. No Azure resource or credential is created by the application.
